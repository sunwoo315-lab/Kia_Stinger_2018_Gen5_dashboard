package com.stinger.dashboard;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;

/** 대시보드를 닫아도 신호를 받고, 내비 위에 DPF 창을 띄운다. */
public final class DashService extends Service {
    private static final long EACH_MS = 500;
    private final Handler main = new Handler();
    private DpfWindow window;
    private HudWindow hud;

    @SuppressWarnings("deprecation")
    @Override public void onCreate() {
        super.onCreate();
        Core.get(this);
        // 아이콘이 없는 알림: 4.2에서는 상태표시줄에 아무것도 나오지 않는다
        startForeground(1, new Notification());
        window = new DpfWindow(this);
        hud = new HudWindow(this);
        main.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, EACH_MS);
            window.update();
            hud.update();
        }
    };

    @Override public int onStartCommand(Intent i, int flags, int id) {
        // v3.4: OBD 미연결 종료 뒤 시스템이 서비스를 다시 띄우지 않게 한다.
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        main.removeCallbacks(tick);
        window.hide();
        hud.hide();
        Core.get(this).saveNow();
        Core.get(this).saveLogs();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) {
        return null;
    }
}
