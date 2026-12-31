package com.stinger.dashboard;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import com.stinger.dashboard.core.CsvName;
import com.stinger.dashboard.core.Drive;
import com.stinger.dashboard.core.Model;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/**
 * 주행 기록. 달리는 동안 2초마다 화면 값과 GPS 위치를 한 줄로 모아, 2분마다 한 번에 파일에 붙인다.
 * 시동을 끄면 2분을 기다리지 않고 바로 저장한다.
 * v3.3: 하루 한 파일(drive_yyyyMMdd.csv)에 이어 쓴다. 같은 날 재시작·재부팅·장시간 공백에도 이어 쓰고,
 * 헤더(항목)가 바뀐 버전이면 그날 _2, _3 파일을 새 헤더로 시작한다. SD카드 복사는 stinger_log.sh가 한다.
 */
final class DriveLog implements LocationListener {
    private static final long ROW_MS = 2000, SAVE_MS = 120000;
    /** 멈춘 뒤 이만큼은 계속 적는다. 신호 대기로 엔진이 잠깐 꺼져도 끊기지 않는다. */
    private static final long TAIL_MS = 60000;
    /** 멈춘 지 이만큼 되면 전원이 꺼질 수 있으니 저장한다. */
    private static final long STOP_MS = 3000;
    private static final long FIX_MS = 5000, RETRY_MS = 60000, TOTAL_MAX = 48L << 20;

    private final Context c;
    private final Model m;
    private final File dir;
    private final Handler io;
    private final Sink sink;
    private final SimpleDateFormat time = new SimpleDateFormat("yyyy-MM-dd,HH:mm:ss", Locale.US);
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
    private final StringBuilder buf = new StringBuilder(24576);
    private Drive.Fix fix;
    private long fixAt = -FIX_MS, askAt = -1, activeAt = -1, rowAt = -1, bufAt;
    private boolean listening, stopSaved;
    /** 지금 쓰는 하루 파일의 날짜(yyyyMMdd)와 이름. */
    private String day, name;
    volatile long bytes;
    volatile int files;
    volatile boolean failed;

    /** v3.4.13: 주행 CSV(PID 값)와 다이노 표본·저장(log·drive·dyno)을 같은 박자로 묶는 다리. */
    interface Sink {
        /** 주행 CSV 한 줄을 버퍼에 넣은 직후(2초 간격) — 다이노 표본도 여기서 넣는다. */
        void row(long now);
        /** 저장할 때 — log(sig)·drive·dyno를 한꺼번에 저장한다. */
        void saveAll();
    }

    DriveLog(Context c, Model m, File dir, Handler io, Sink sink) {
        this.c = c;
        this.m = m;
        this.dir = dir;
        this.io = io;
        this.sink = sink;
        io.post(new Runnable() {
            @Override public void run() {
                trim(null);
            }
        });
    }

    // ---- GPS

    /** 내비가 쓰는 것과 같은 안드로이드 GPS를 함께 듣는다. 못 켜면 1분 뒤에 다시 해 본다. */
    private void listen(long now, boolean on) {
        if (on == listening || on && askAt >= 0 && now - askAt < RETRY_MS) return;
        askAt = now;
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return;
        try {
            if (on) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            else {
                lm.removeUpdates(this);
                askAt = -1;
            }
            listening = on;
        } catch (RuntimeException e) {
            Log.w("StingerDash", "gps", e);
        }
    }

    boolean gps(long now) {
        return now - fixAt < FIX_MS;
    }

    @Override public void onLocationChanged(Location l) {
        if (l.getLatitude() == 0 && l.getLongitude() == 0) return;
        Drive.Fix f = new Drive.Fix();
        f.lat = l.getLatitude();
        f.lon = l.getLongitude();
        if (l.hasAltitude()) f.alt = l.getAltitude();
        if (l.hasSpeed()) f.kmh = l.getSpeed() * 3.6;
        if (l.hasBearing()) f.dir = l.getBearing();
        if (l.hasAccuracy()) f.acc = l.getAccuracy();
        fix = f;
        fixAt = SystemClock.elapsedRealtime();
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}

    @Override public void onProviderEnabled(String p) {}

    @Override public void onProviderDisabled(String p) {}

    // ---- 기록

    /** 차량 신호가 하나도 안 와도 GPS로 달리는 것을 알면 적는다. */
    private boolean active(long now) {
        return m.engine() == 1 || m.shown("spd") > 0 || m.shown("flow") > .05 || gps(now) && fix.kmh >= 5;
    }

    void tick(long now) {
        listen(now, m.s.log);
        if (active(now)) {
            activeAt = now;
            stopSaved = false;
        }
        boolean go = m.s.log && activeAt >= 0 && now - activeAt <= TAIL_MS;
        if (go && (rowAt < 0 || now - rowAt >= ROW_MS)) {
            Date when = new Date();
            String d = dayFmt.format(when);
            // 날짜가 바뀔 때만 다음 날 파일로 간다. 같은 날은 재시작·재부팅·오랜 공백에도 이어 쓴다.
            if (name == null || !d.equals(day)) {
                sink.saveAll();
                day = d;
                name = pick(d);
            }
            rowAt = rowAt < 0 || now - rowAt >= ROW_MS * 2 ? now : rowAt + ROW_MS;
            if (buf.length() == 0) bufAt = now;
            Drive.row(buf, time.format(when), gps(now) ? fix : null, m);
            sink.row(now);
        }
        boolean stop = !stopSaved && now - activeAt >= STOP_MS;
        if (buf.length() == 0 || go && !stop && now - bufAt < SAVE_MS) return;
        if (stop) stopSaved = true;
        sink.saveAll();
    }

    /** 지금까지를 저장하고 다음 줄부터 날짜에 맞는 파일을 다시 고른다(재부팅·시계 보정). */
    void cut() {
        sink.saveAll();
        name = null;
        day = null;
    }

    /** 그 날짜의 기존 파일 중 헤더가 지금과 같은 가장 높은 번호를 고른다. 없으면 다음 번호(새 헤더). */
    private String pick(String d) {
        String header = Drive.header();
        File[] a = dir.listFiles();
        int max = 0, bestK = 0;
        String best = null;
        if (a != null) {
            for (File f : a) {
                int k = CsvName.number(f.getName(), "drive_", d);
                if (k < 1) continue;
                if (k > max) max = k;
                if (k >= bestK && headerMatches(f, header)) {
                    bestK = k;
                    best = f.getName();
                }
            }
        }
        return best != null ? best : CsvName.drive(d, max + 1);
    }

    /** 기존 파일의 첫 줄이 지금 Drive.header()와 같은지. 빈 파일은 새 헤더를 써도 되므로 맞다고 본다. */
    private static boolean headerMatches(File f, String header) {
        if (f.length() == 0) return true;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] b = new byte[(int) Math.min(4096, f.length())];
            int n = in.read(b);
            int end = 0;
            while (end < n && b[end] != '\n') end++;
            return CsvName.headerMatches(new String(b, 0, end, "UTF-8"), header);
        } catch (IOException e) {
            return false;
        } finally {
            Store.close(in);
        }
    }

    void save() {
        if (buf.length() == 0) return;
        final String s = buf.toString();
        final File f = new File(dir, name);
        buf.setLength(0);
        io.post(new Runnable() {
            @Override public void run() {
                append(f, s);
            }
        });
    }

    private void append(File f, String s) {
        FileOutputStream o = null;
        long old = f.length();
        try {
            boolean first = old == 0;
            if (first) {
                dir.mkdirs();
                trim(f);
            }
            byte[] b = (first ? Drive.header() + s : s).getBytes("UTF-8");
            o = new FileOutputStream(f, true);
            o.write(b);
            o.getFD().sync();
            bytes += b.length;
            if (first) files++;
            failed = false;
        } catch (IOException e) {
            failed = true;
            Log.w("StingerDash", "drive log failed", e);
            // 자리가 없어 쓰다 만 줄은 지운다. 다음 줄이 거기에 이어 붙으면 칸이 밀린다
            try {
                if (o != null) o.getChannel().truncate(old);
            } catch (IOException x) {
                // 지우지 못해도 다음 저장은 계속한다
            }
        } finally {
            Store.close(o);
        }
    }

    /** 이 앱이 만든 주행 기록만, 오래된 것부터 지운다. */
    private void trim(File keep) {
        File[] a = dir.listFiles();
        if (a == null) return;
        Arrays.sort(a);
        long sum = 0;
        for (File f : a) sum += f.length();
        int n = a.length;
        for (File f : a) {
            if (sum <= TOTAL_MAX) break;
            long l = f.length();
            if (f.equals(keep) || !f.getName().startsWith("drive_") || !f.delete()) continue;
            sum -= l;
            n--;
        }
        bytes = sum;
        files = n;
    }
}
