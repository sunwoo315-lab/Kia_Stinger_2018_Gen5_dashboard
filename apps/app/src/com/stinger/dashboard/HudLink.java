package com.stinger.dashboard;

import android.os.SystemClock;
import android.util.Log;

import com.stinger.dashboard.core.Hud;
import com.stinger.dashboard.core.NowPlaying;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;

/** HW301 dongle shim의 경로 안내·노래 정보 HUD UDP(38888)를 받아 Hud와 NowPlaying에 넣는다. 앱 전체에서 하나(Core)만 만든다. */
final class HudLink {
    private static final String TAG = "StingerDash";
    private final Hud hud;
    private final NowPlaying nowPlaying;
    private final HudLog hudLog;
    private final HudBridge bridge;
    private volatile boolean running = true;
    private DatagramSocket socket;
    private Thread thread;

    HudLink(Hud hud, NowPlaying nowPlaying, HudLog hudLog, HudBridge bridge) {
        this.hud = hud;
        this.nowPlaying = nowPlaying;
        this.hudLog = hudLog;
        this.bridge = bridge;
    }

    void start() {
        if (thread != null) return;
        thread = new Thread(new Runnable() {
            @Override public void run() {
                loop();
            }
        }, "hud-udp");
        thread.setDaemon(true);
        thread.start();
    }

    void stop() {
        running = false;
        DatagramSocket s = socket;
        if (s != null) s.close();
    }

    private void loop() {
        byte[] buf = new byte[8192];
        int ok = 0, bad = 0, err = 0;
        while (running) {
            try {
                if (socket == null) {
                    DatagramSocket s = new DatagramSocket(null);
                    s.setReuseAddress(true);
                    s.bind(new InetSocketAddress(Hud.PORT));
                    s.setSoTimeout(1000);
                    socket = s;
                    Log.i(TAG, "hud udp :" + Hud.PORT);
                }
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(p);
                } catch (java.net.SocketTimeoutException te) {
                    if (bridge != null) bridge.onSnap(hud.snap(SystemClock.elapsedRealtime()), SystemClock.elapsedRealtime());
                    continue;
                }
                long now = SystemClock.elapsedRealtime();
                boolean a = hud.feed(p.getData(), p.getOffset(), p.getLength(), now);
                boolean b = nowPlaying.feed(p.getData(), p.getOffset(), p.getLength(), now);
                if (a || b) {
                    int o = p.getOffset(), id = p.getLength() >= 6 ?
                        (p.getData()[o + 4] & 0xff) << 8 | (p.getData()[o + 5] & 0xff) : 0;
                    if (a) {
                        Hud.Snap snap = hud.snap(now);
                        hudLog.route(snap, id, p.getLength());
                        if (bridge != null) bridge.onSnap(snap, now);
                    }
                    if (b) hudLog.media(nowPlaying.snap(now), id, p.getLength());
                    if (++ok == 1 || ok % 1000 == 0) Log.i(TAG, "hud udp packets=" + ok);
                } else if (bad++ < 3) {
                    Log.w(TAG, "hud udp bad len=" + p.getLength());
                }
            } catch (Exception e) {
                if (!running) break;
                DatagramSocket s = socket;
                socket = null;
                if (s != null) s.close();
                if (err++ < 3) Log.w(TAG, "hud udp", e);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    break;
                }
            }
        }
    }
}
