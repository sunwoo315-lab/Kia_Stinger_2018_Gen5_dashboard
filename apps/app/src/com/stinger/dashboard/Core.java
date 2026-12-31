package com.stinger.dashboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.util.SparseArray;
import android.util.SparseIntArray;

import com.stinger.dashboard.core.Cfg;
import com.stinger.dashboard.core.Dyno;
import com.stinger.dashboard.core.Elm;
import com.stinger.dashboard.core.ExitWatch;
import com.stinger.dashboard.core.Hud;
import com.stinger.dashboard.core.IgnWatch;
import com.stinger.dashboard.core.Item;
import com.stinger.dashboard.core.Items;
import com.stinger.dashboard.core.Model;
import com.stinger.dashboard.core.NowPlaying;
import com.stinger.dashboard.core.Obd;
import com.stinger.dashboard.core.Src;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** 앱 전체에 하나. 신호를 받아 계산하고 저장하는 일을 모두 주 스레드에서 이어 준다. */
final class Core implements CanLink.Sink, ObdLink.Sink, Store.Newer {
    private static final long TICK_MS = 250, ENGINE_WAIT_MS = 15000;
    /** 시동 중 OBD 연결이 없을 때 앱을 끄라고 MainActivity에 알리는 앱 내부 방송. */
    static final String ACTION_EXIT = "com.stinger.dashboard.action.EXIT";
    private static Core one;

    final Model model = new Model();
    final Handler main = new Handler(Looper.getMainLooper());
    final Recorder rec;
    final DriveLog drive;
    /** F1 3번 다이노 버킷(월 누적, CSV는 DynoLog가 drive 폴더에 쓴다). */
    final Dyno dyno;
    final DynoLog dynoLog;
    final CanLink link;
    final ObdLink obd;
    /** HW301 브리지가 보내는 CarPlay 경로 안내(UDP 38888). */
    final Hud hud = new Hud();
    /** 같은 UDP 채널로 오는 CarPlay 노래 정보(0x5001). */
    final NowPlaying nowPlaying = new NowPlaying();
    /** HUD/노래 패킷 수신 내역을 파일(hud.log)에 남겨 SD카드로 복사되게 한다. */
    final HudLog hudLog;
    private final HudBridge hudBridge;
    private final HudLink hudLink;
    private final Context app;
    private final Handler io;
    private final Store store;
    private final SparseIntArray canOf = new SparseIntArray();
    private final SparseArray<long[]> seen = new SparseArray<long[]>();
    private long monthAt = -1, engineAt = -1;
    private boolean engineSignal;
    private final IgnWatch ign = new IgnWatch();
    private final ExitWatch exitWatch = new ExitWatch();
    private boolean exiting;

    static Core get(Context c) {
        if (one == null) one = new Core(c.getApplicationContext());
        return one;
    }

    private Core(Context c) {
        app = c.getApplicationContext();
        HandlerThread t = new HandlerThread("io", Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        io = new Handler(t.getLooper());
        rec = new Recorder(c, io, main);
        quietCrash();
        store = new Store(c.getFilesDir(), io, main, this);
        model.load(store.load());
        model.now = SystemClock.elapsedRealtime();
        dyno = new Dyno();
        dynoLog = new DynoLog(c, io, dyno);
        drive = new DriveLog(c, model, Recorder.folder(c, "drive"), io, new DriveLog.Sink() {
            @Override public void row(long now) {
                dynoLog.sample(now, model);
            }
            @Override public void saveAll() {
                saveLogs();
            }
        });
        for (int[] a : Items.LG) canOf.put(a[0], a[1]);
        link = new CanLink(main, this);
        link.start();
        obd = new ObdLink(c, main, this);
        obd.start();
        hudLog = new HudLog(app);
        hudBridge = new HudBridge(app, hudLog);
        hudLink = new HudLink(hud, nowPlaying, hudLog, hudBridge);
        hudLink.start();
        main.post(tick);
        // 내비가 전원을 끄기 직전에 알린다. 아직 저장하지 않은 기록을 바로 저장한다
        IntentFilter off = new IntentFilter("com.lge.ivi.action.PREPARE_SYSTEM_OFF");
        off.addAction(Intent.ACTION_SHUTDOWN);
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                saveLogs();
                saveNow();
            }
        }, off);
    }

    /** 오류가 나도 내비 화면에 "중지되었습니다" 창을 띄우지 않는다. 내용은 기록에 남기고, 서비스는 시스템이 다시 켠다. */
    private void quietCrash() {
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                Log.e("StingerDash", "crash", e);
                rec.crash(e);
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, TICK_MS);
            long now = SystemClock.elapsedRealtime();
            if (monthAt < 0 || now - monthAt > 60000) {
                monthAt = now;
                Calendar c = Calendar.getInstance();
                int y = c.get(Calendar.YEAR);
                model.month = y < 2026 || y > 2050 ? 0 : y * 12 + c.get(Calendar.MONTH);
            }
            model.tick(now);
            int ig = ignState();
            // 자동 화면은 시동을 켤 때마다 꺼진 상태로 시작한다
            if (ign.started(ig, now)) model.s.autoShow = false;
            obd.sync(model.s.obdMac, model.s.obdUsb, ig == IgnWatch.ON, wantObd(), model.s.sniffRaw);
            if (model.engine() != 1) engineAt = -1;
            else if (engineAt < 0) engineAt = now;
            rec.events(model.events);
            rec.tick(now);
            drive.tick(now);
            if (model.save) saveNow();
            // v3.4(B안): 시동 중 OBD(Bluetooth/USB) 미연결이 60초 이어지면 앱을 끈다.
            if (!exiting && exitWatch.due(ig, obd.status().startsWith("연결됨"), now)) exitNoObd(now);
        }
    };

    /** 시동 중 OBD 연결이 없는 상태가 60초 이어졌을 때. 로그·상태를 끝까지 저장한 뒤 앱과 서비스를 닫는다. */
    private void exitNoObd(long now) {
        if (exiting) return;
        exiting = true;
        rec.line(now, "obd 종료: 시동 중 OBD 연결 없음 60초");
        saveLogs();
        saveNow();
        waitIo(1500);
        app.stopService(new Intent(app, DashService.class));
        app.sendBroadcast(new Intent(ACTION_EXIT).setPackage(app.getPackageName()));
        main.postDelayed(new Runnable() {
            @Override public void run() {
                Process.killProcess(Process.myPid());
            }
        }, 800);
    }

    /** io 스레드에 이미 넣은 저장 작업(기록·상태)이 끝날 때까지 잠깐 기다린다. */
    private void waitIo(long ms) {
        final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        io.post(new Runnable() {
            @Override public void run() {
                done.countDown();
            }
        });
        try {
            done.await(ms, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** log(sig)·주행 CSV(OBD PID)·다이노 CSV를 같은 시점에 한꺼번에 저장한다. */
    void saveLogs() {
        rec.flush();
        drive.save();
        dynoLog.flush();
    }

    void saveNow() {
        model.save = false;
        store.save(model.save());
    }

    void rebooted() {
        model.rebooted();
        model.s.autoShow = false;
        drive.cut();
        exitWatch.reset();
    }

    /** 부팅 방송을 받거나 대시보드를 열면 저장 파일이 더 새로운지 본다. */
    void recheck() {
        store.check();
    }

    @Override public void onNewer(Properties p) {
        model.load(p);
        rebooted();
        model.now = SystemClock.elapsedRealtime();
        rec.line(SystemClock.elapsedRealtime(), "state reloaded");
    }

    @Override public void onLink(boolean up) {
        rec.linked(SystemClock.elapsedRealtime(), up);
    }

    @Override public void onMessage(int lg, byte[] d, long t) {
        if (d == null) return;
        rec.message(lg, d, t);
        long[] s = seen.get(lg);
        if (s == null) seen.put(lg, s = new long[1]);
        s[0] = t;
        if (lg >= 0x8800) engineSignal = true;
        int can = canOf.get(lg, -1);
        if (can < 0) return;
        // 0x88xx는 앞의 2바이트가 신호 번호이고 뒤가 데이터다
        if (lg >= 0x8800 && d.length > 8) {
            byte[] x = new byte[d.length - 2];
            System.arraycopy(d, 2, x, 0, x.length);
            d = x;
        }
        model.frame(can, d, t);
    }

    @Override public void onLast(int lg, byte[] d, long t) {
        if (d == null) return;
        int can = canOf.get(lg, -1);
        if (can < 0 || model.frame(can) != null && model.frame(can).t > t - 1000) return;
        rec.last(lg, d, t);
        model.frame(can, d, t);
    }

    // ---- OBD 어댑터

    @Override public void onObd(Obd.Req r, int state, byte[] d, long t) {
        if (state == Elm.OK && d != null && d.length > 0) model.frame(r.key, d, t);
    }

    /** 엿듣기(ATMA)로 얻은 다른 진단기의 OBD 응답도 같은 신호 자리에 넣는다. */
    @Override public void onSniff(int key, byte[] d, long t) {
        if (d != null && d.length > 0) model.frame(key, d, t);
    }

    @Override public void onObdLine(String s) {
        rec.line(SystemClock.elapsedRealtime(), s);
    }

    private int ignState() {
        Model.Frame f = model.frame(Items.AVN);
        if (f == null || f.d.length <= 2 || model.now - f.t > Model.FAST_MS) return IgnWatch.UNKNOWN;
        return (f.d[2] & 2) != 0 ? IgnWatch.ON : IgnWatch.OFF;
    }

    /** 켜 둔 항목이 쓸 수 있는 OBD 요청 번호들. 고른 출처가 CAN이어도 OBD 대체 출처를 받아 둔다. */
    private Set<Integer> wantObd() {
        Set<Integer> keys = new HashSet<Integer>();
        for (Item i : Items.ALL.values()) {
            Cfg c = model.cfg.get(i.id);
            if (c == null || Cfg.OFF.equals(c.src)) continue;
            for (Src q : i.src) {
                if (q.type == Src.OBD || q.type == Src.FIXED && Obd.has(q.can)) keys.add(q.can);
            }
        }
        return keys;
    }

    // ---- 연결 상태 화면

    /** 최근 5초 안에 온 메시지 종류의 수. */
    int arriving() {
        long now = SystemClock.elapsedRealtime();
        int n = 0;
        for (int i = 0; i < seen.size(); i++) if (now - seen.valueAt(i)[0] <= 5000) n++;
        return n;
    }

    boolean everReceived() {
        return seen.size() > 0;
    }

    /** 고른 신호 가운데 이 차의 내비가 원래 보내지 않는 것의 수. 한 번이라도 왔으면 세지 않는다. */
    int absent() {
        int n = 0;
        for (int[] m : Items.LG) if (Items.absent(m[1]) && model.frame(m[1]) == null && used(m[1])) n++;
        return n;
    }

    /** 화면 값에 쓰는데 최근 5초 동안 오지 않은 신호. 원래 안 오는 신호는 absent()로 따로 센다. */
    ArrayList<Integer> missing() {
        long now = SystemClock.elapsedRealtime();
        ArrayList<Integer> a = new ArrayList<Integer>();
        for (int[] m : Items.LG) {
            Model.Frame f = model.frame(m[1]);
            // 바뀔 때만 오는 신호는 아직 안 왔어도 빠진 것이 아니다
            if (Items.onChange(m[1]) && alive()) continue;
            if (f == null && Items.absent(m[1])) continue;
            if ((f == null || now - f.t > 5000) && used(m[1])) a.add(m[1]);
        }
        return a;
    }

    /** 내비 제어기의 상태 신호가 오고 있는지. */
    private boolean alive() {
        Model.Frame f = model.frame(Items.AVN);
        return f != null && SystemClock.elapsedRealtime() - f.t <= 5000;
    }

    /** 엔진이 도는데도 내비가 엔진 쪽 신호(0x88xx)도 OBD 값도 보내지 않는지.
     *  OBD 어댑터가 연결(또는 엿듣기) 중이면 "어댑터가 필요합니다" 경고를 내지 않는다(v3.3 오탐 수정). */
    boolean noEngineSignal() {
        if (!Double.isNaN(model.shown("rpm"))) return false;
        if (obd.status().startsWith("연결됨")) return false;
        return !engineSignal && engineAt >= 0 && SystemClock.elapsedRealtime() - engineAt >= ENGINE_WAIT_MS;
    }

    private boolean used(int can) {
        for (Item i : Items.ALL.values()) {
            Src q = i.find(model.cfg.get(i.id).src);
            if (q != null && q.can == can) return true;
        }
        return false;
    }

    /** 오지 않는 차량 신호를 한 번씩 요청한다. 요청한 수를 돌려준다. */
    int askMissing() {
        long now = SystemClock.elapsedRealtime();
        rec.full(now, 30000);
        int n = 0;
        for (int can : missing()) {
            if (can >= 0x800) continue;   // 신호 번호가 없는 내비 메시지
            if (!link.ask(can)) break;
            rec.line(now, "ask " + Integer.toHexString(can));
            n++;
        }
        return n;
    }
}
