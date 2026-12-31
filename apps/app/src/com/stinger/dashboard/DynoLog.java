package com.stinger.dashboard;

import android.content.Context;
import android.os.Handler;
import android.util.Log;

import com.stinger.dashboard.core.Dyno;
import com.stinger.dashboard.core.Model;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 다이노 월별 누적 저장. drive 폴더(주행 CSV와 같은 곳)에 dyno_YYYY-MM.csv 로 남긴다.
 * 표본은 주행 CSV(OBD PID 값)와 같은 2초 박자(DriveLog.Sink.row)에서만 넣고,
 * 파일 쓰기도 DriveLog가 저장할 때 Core.saveLogs()가 log(sig)·drive·dyno를 한꺼번에 부른다.
 */
final class DynoLog {
    private final File dir;
    private final Handler io;
    private final Dyno dyno;
    private final SimpleDateFormat monthFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
    private String month;
    private boolean dirty;

    DynoLog(Context c, Handler io, Dyno dyno) {
        this.dir = Recorder.folder(c, "drive");
        this.io = io;
        this.dyno = dyno;
        month = monthFmt.format(new Date());
        load(month);
    }

    String month() { return month; }
    boolean dirty() { return dirty; }

    /** 주행 CSV 한 줄을 쓰는 박자에서 한 번: 이번 달 버킷에 OBD PID 값(rpm·부하·토크·마력)을 누적한다. */
    void sample(long now, Model m) {
        String mk = monthFmt.format(new Date());
        if (!mk.equals(month)) {
            flush();
            month = mk;
            load(mk);
        }
        double rpm = m.shown("rpm"), load = m.shown("load"), tq = m.shown("ctq");
        if (Double.isNaN(rpm) || Double.isNaN(load) || Double.isNaN(tq)) return;
        double hp = tq * rpm / 7023.0;
        if (dyno.add(rpm, load, tq, hp, now, m.gear())) dirty = true;
    }

    /** 쌓인 버킷을 이번 달 CSV 전체(108셀)로 쓴다. dirty가 아니면 아무 일도 안 한다. */
    void flush() {
        if (!dirty) return;
        dirty = false;
        final String mk = month;
        final String csv = dyno.toCsv(mk);
        final File f = new File(dir, Dyno.fileName(mk));
        io.post(new Runnable() {
            @Override public void run() {
                write(f, csv);
            }
        });
    }

    private void load(String mk) {
        dyno.clear();
        File f = new File(dir, Dyno.fileName(mk));
        if (!f.isFile() || f.length() == 0) return;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] b = new byte[(int) Math.min(f.length(), 1 << 20)];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            if (n > 0) dyno.loadCsv(new String(b, 0, n, "UTF-8"));
        } catch (IOException e) {
            Log.w("StingerDash", "dyno load failed", e);
        } finally {
            Store.close(in);
        }
    }

    /** 임시 파일에 다 쓴 뒤 바꿔 끼운다(중간에 끊겨도 이전 CSV가 남게). */
    private static void write(File f, String s) {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream o = null;
        try {
            f.getParentFile().mkdirs();
            o = new FileOutputStream(tmp, false);
            o.write(s.getBytes("UTF-8"));
            o.getFD().sync();
            Store.close(o);
            o = null;
            if (f.exists() && !f.delete()) {
                // 지우지 못하면 아래 rename이 실패할 수 있다. 그때는 직접 덮어쓴다.
            }
            if (!tmp.renameTo(f)) {
                o = new FileOutputStream(f, false);
                o.write(s.getBytes("UTF-8"));
                o.getFD().sync();
                Store.close(o);
                o = null;
                tmp.delete();
            }
        } catch (IOException e) {
            Log.w("StingerDash", "dyno save failed", e);
        } finally {
            Store.close(o);
        }
    }
}
