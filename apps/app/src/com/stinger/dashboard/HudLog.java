package com.stinger.dashboard;

import android.content.Context;
import android.os.SystemClock;

import com.stinger.dashboard.core.Hud;
import com.stinger.dashboard.core.NowPlaying;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.Charset;

/**
 * HW301 브리지에서 온 경로 안내/노래 정보 패킷을 수신한 내역을 앱 로그 폴더의 hud.log에 남긴다.
 * SD카드 복사 스크립트(stinger_log.sh)가 이 파일을 StingerDash/log/hud.log로 옮기므로,
 * 동글에 로그가 남지 않아도 SD카드에서 HUD/음악 데이터가 들어왔는지 확인할 수 있다.
 */
final class HudLog {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final File file;
    private String lastRoute = "", lastMedia = "";
    private long routeAt, mediaAt;
    private int routePackets, mediaPackets;

    HudLog(Context c) {
        File dir = Recorder.folder(c, "log");
        try {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        } catch (RuntimeException e) {
            // 폴더를 못 만들어도 FileOutputStream이 다시 시도한다
        }
        file = new File(dir, "hud.log");
        line("S " + System.currentTimeMillis() + " hud.log started");
    }

    /** HUD 패킷(0x5201/0x5202/0x5204/0x5203)을 받은 직후의 상태. 바뀌지 않으면 10초에 한 줄만 남긴다. */
    synchronized void route(Hud.Snap s, int id, int len) {
        long now = SystemClock.elapsedRealtime();
        routePackets++;
        String key = id + "|" + s.routeState + "|" + s.type + "|" + s.distance + "|" + s.road + "|" + s.nextRoad;
        if (key.equals(lastRoute) && now - routeAt < 10000) return;
        lastRoute = key;
        routeAt = now;
        line("R " + System.currentTimeMillis() + " id=0x" + Integer.toHexString(id) + " n=" + len +
            " active=" + (s.active ? 1 : 0) + " route=" + s.routeState + " type=" + s.type +
            " dist=" + clean(s.distance) + " road=" + clean(s.road) + " next=" + (s.nextRoad ? 1 : 0) +
            " cur=" + clean(s.currentRoad) + " after=" + clean(s.afterRoad) + " desc=" + clean(s.desc) +
            " pkts=" + routePackets);
    }

    /** 노래 정보 패킷(0x5001)을 받은 직후의 상태. 바뀌지 않으면 30초에 한 줄만 남긴다. */
    synchronized void media(NowPlaying.Snap s, int id, int len) {
        long now = SystemClock.elapsedRealtime();
        mediaPackets++;
        String key = id + "|" + s.status + "|" + s.title + "|" + s.artist + "|" + s.album + "|" + s.app;
        if (key.equals(lastMedia) && now - mediaAt < 30000) return;
        lastMedia = key;
        mediaAt = now;
        line("M " + System.currentTimeMillis() + " id=0x" + Integer.toHexString(id) + " n=" + len +
            " active=" + (s.active ? 1 : 0) + " status=" + s.status + " playing=" + (s.playing ? 1 : 0) +
            " title=" + clean(s.title) + " artist=" + clean(s.artist) + " album=" + clean(s.album) +
            " app=" + clean(s.app) + " elapsed=" + s.elapsed + " dur=" + s.duration + " pkts=" + mediaPackets);
    }

    /** HUD 브리지(클러스터 TBT 전송) 상태를 같은 로그에 남긴다. */
    synchronized void bridge(String msg) {
        line("B " + System.currentTimeMillis() + " " + (msg == null ? "" : msg));
    }

    private static String clean(String s) {
        if (s == null) return "-";
        StringBuilder b = new StringBuilder(Math.min(s.length(), 120));
        boolean space = false;
        for (int i = 0; i < s.length() && b.length() < 120; i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                space = b.length() > 0;
            } else if (c == ' ') {
                if (!space) b.append(' ');
                space = true;
            } else {
                b.append(c);
                space = false;
            }
        }
        String r = b.toString().trim();
        return r.length() == 0 ? "-" : r;
    }

    private void line(String s) {
        FileOutputStream o = null;
        try {
            o = new FileOutputStream(file, true);
            o.write((s + "\n").getBytes(UTF8));
        } catch (Exception e) {
            // 로그를 못 써도 HUD 동작에는 영향이 없다
        } finally {
            if (o != null) {
                try {
                    o.close();
                } catch (Exception e) {
                    // 무시
                }
            }
        }
    }
}
