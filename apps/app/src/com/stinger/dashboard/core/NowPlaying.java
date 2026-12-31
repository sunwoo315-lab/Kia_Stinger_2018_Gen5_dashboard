package com.stinger.dashboard.core;

import java.nio.charset.Charset;

/**
 * HW301 shim이 UDP 38888("STG1"...)로 보내는 iAP2 NowPlayingUpdate(0x5001)를 풀어 지금 재생 중인 곡을 들고 있는다.
 *
 * 0x5001은 바뀐 항목만 담은 델타라 없는 항목은 앞 값을 유지하고, 빈 문자열은 그 항목을 지운다.
 * 바깥 TLV 그룹 0(MediaItemAttributes): 1 제목, 4 길이(ms,u32), 6 앨범, 12 아티스트, 14 앨범 아티스트, 16 장르, 18 작곡
 * 바깥 TLV 그룹 1(PlaybackAttributes): 0 상태(0 정지,1 재생,2 일시정지,3 앞으로 탐색,4 뒤로 탐색),
 *   1 경과(ms,u32), 2 큐 번호, 3 큐 개수, 7 앱 이름, 0x10 앱 번들 ID
 *
 * UDP 수신 스레드가 feed()로 넣고 화면 스레드가 snap()으로 읽으므로 공개 메서드는 synchronized다.
 */
public final class NowPlaying {
    public static final int MSG_UPDATE = 0x5001;
    public static final int STATUS_STOPPED = 0, STATUS_PLAYING = 1, STATUS_PAUSED = 2,
        STATUS_SEEK_FORWARD = 3, STATUS_SEEK_BACKWARD = 4;
    /** 재생 중에는 경과 시간 갱신이 계속 와야 한다. 이만큼 끊기면 연결이 끊긴 것으로 본다. */
    public static final long STALE_PLAYING_MS = 120000L;
    /** 일시정지·정지 상태에서는 갱신이 드물어 오래 유지한다. */
    public static final long STALE_IDLE_MS = 30 * 60 * 1000L;
    /** 곡 제목은 바뀐 뒤 이만큼만 보여준다. */
    public static final long TITLE_AFTER_MS = 5000L;
    /** 그리고 곡 길이를 알면 끝나기 이만큼 전부터 다시 보여준다. */
    public static final long TITLE_BEFORE_MS = 5000L;

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** 화면이 한 번에 읽는 값. */
    public static final class Snap {
        public final boolean active;
        public final boolean playing;
        public final int status;
        public final String title, artist, album, app;
        /** 패킷이 알려준 경과 시간(ms). 모르면 -1. */
        public final long elapsed;
        /** 곡 길이(ms). 모르면 -1. */
        public final long duration;
        /** 경과 시간을 받은 시각(elapsedRealtime). */
        public final long at;
        /** 제목이 지금 곡으로 바뀐 시각(elapsedRealtime). 제목이 없으면 0. */
        public final long titleAt;

        Snap(boolean active, boolean playing, int status, String title, String artist, String album, String app,
             long elapsed, long duration, long at, long titleAt) {
            this.active = active;
            this.playing = playing;
            this.status = status;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.app = app;
            this.elapsed = elapsed;
            this.duration = duration;
            this.at = at;
            this.titleAt = titleAt;
        }

        /**
         * 지금 제목을 보여줄 때인지: 제목이 바뀐 뒤 5초 안이거나, 곡 길이를 알 때 끝나기 5초 전부터.
         * (iAP2는 곡이 바뀐 뒤에야 새 제목을 주므로 "바뀌기 전"은 곡 길이·경과 시간으로 판단한다.)
         */
        public boolean titleVisible(long now) {
            if (title.length() == 0) return false;
            if (titleAt > 0 && now >= titleAt && now - titleAt <= TITLE_AFTER_MS) return true;
            if (playing && duration > 0 && elapsed >= 0) {
                long e = elapsedAt(now);
                if (e >= 0 && duration - e <= TITLE_BEFORE_MS) return true;
            }
            return false;
        }

        /** now 시점에 화면에 표시할 경과 시간. 재생 중이면 받은 뒤 흐른 시간만큼 늘리고 곡 길이에서 멈춘다. */
        public long elapsedAt(long now) {
            if (elapsed < 0) return -1;
            if (!playing || now <= at) return elapsed;
            long v = elapsed + (now - at);
            if (duration > 0 && v > duration) v = duration;
            return v;
        }
    }

    private int status = -1;
    private String title = "", artist = "", album = "", app = "";
    private long elapsed = -1, duration = -1;
    private long at, titleAt;

    private static int be16(byte[] b, int o) {
        return (b[o] & 0xff) << 8 | (b[o + 1] & 0xff);
    }

    private static long beNum(byte[] b, int o, int n) {
        long v = 0;
        for (int i = 0; i < n; i++) v = v << 8 | (b[o + i] & 0xff);
        return v;
    }

    private static String beStr(byte[] b, int o, int n) {
        int e = o + n;
        while (e > o && b[e - 1] == 0) e--;
        String s = new String(b, o, e - o, UTF8).trim();
        int z = s.indexOf('\0');
        return z >= 0 ? s.substring(0, z).trim() : s;
    }

    /** TLV 사슬이 [base, base+n)을 정확히 채우는지. */
    private static boolean chain(byte[] b, int base, int n) {
        int end = base + n, o = base;
        while (o < end) {
            if (o + 4 > end) return false;
            int pl = be16(b, o);
            if (pl < 4 || o + pl > end) return false;
            o += pl;
        }
        return o == end;
    }

    /**
     * UDP 데이터그램 하나("STG1" + 0x5001 메시지)를 풀어 상태에 반영한다.
     * 형식이 틀리면 아무것도 바꾸지 않고 false.
     */
    public synchronized boolean feed(byte[] pkt, int off, int len, long now) {
        if (pkt == null || off < 0 || len < 8 || off + len > pkt.length) return false;
        if (pkt[off] != 'S' || pkt[off + 1] != 'T' || pkt[off + 2] != 'G' || pkt[off + 3] != '1') return false;
        int id = be16(pkt, off + 4), n = be16(pkt, off + 6);
        if (id != MSG_UPDATE || n < 6 || n != len - 8) return false;
        int b = off + 8;
        if (pkt[b] != 0x40 || pkt[b + 1] != 0x40) return false;
        if (be16(pkt, b + 2) != n || be16(pkt, b + 4) != id) return false;
        if (!chain(pkt, b + 6, n - 6)) return false;

        // 먼저 끝까지 검사해 잘못된 메시지는 하나도 반영하지 않는다.
        int end = b + n;
        boolean seen0 = false, seen1 = false;
        for (int o = b + 6; o < end; ) {
            int pl = be16(pkt, o), gid = be16(pkt, o + 2), gl = pl - 4, go = o + 4;
            if (gid == 0 || gid == 1) {
                if (gid == 0 ? seen0 : seen1) return false;
                if (gid == 0) seen0 = true;
                else seen1 = true;
                if (gl < 4 || !chain(pkt, go, gl)) return false;
                for (int p = go; p < go + gl; ) {
                    int sl = be16(pkt, p), sid = be16(pkt, p + 2), vl = sl - 4;
                    if (gid == 1) {
                        int v = vl > 0 ? pkt[p + 4] & 0xff : 0;
                        if (sid == 0 && (vl != 1 || v > 4)) return false;
                        if ((sid == 5 || sid == 6) && (vl != 1 || v > 2)) return false;
                        if ((sid == 1 || sid == 2 || sid == 3 || sid == 4) && vl != 4) return false;
                    } else if (sid == 4 && vl != 4) {
                        return false;
                    }
                    p += sl;
                }
            }
            o += pl;
        }

        boolean hasTitle = false, hasArtist = false, hasAlbum = false, hasApp = false;
        boolean hasElapsed = false, hasDuration = false, hasStatus = false;
        String nTitle = null, nArtist = null, nAlbum = null, nApp = null;
        long nElapsed = 0, nDuration = 0;
        int nStatus = -1;
        for (int o = b + 6; o < end; ) {
            int pl = be16(pkt, o), gid = be16(pkt, o + 2), gl = pl - 4, go = o + 4;
            for (int p = go; p < go + gl; ) {
                int sl = be16(pkt, p), sid = be16(pkt, p + 2), vl = sl - 4, vo = p + 4;
                if (gid == 0) {
                    switch (sid) {
                        case 1: nTitle = beStr(pkt, vo, vl); hasTitle = true; break;
                        case 4: nDuration = beNum(pkt, vo, 4); hasDuration = true; break;
                        case 6: nAlbum = beStr(pkt, vo, vl); hasAlbum = true; break;
                        case 12: nArtist = beStr(pkt, vo, vl); hasArtist = true; break;
                        default: break;
                    }
                } else {
                    switch (sid) {
                        case 0: nStatus = pkt[vo] & 0xff; hasStatus = true; break;
                        case 1: nElapsed = beNum(pkt, vo, 4); hasElapsed = true; break;
                        case 7: nApp = beStr(pkt, vo, vl); hasApp = true; break;
                        default: break;
                    }
                }
                p += sl;
            }
            o += pl;
        }

        String oldTitle = title;
        if (hasTitle) {
            title = nTitle;
            if (nTitle.length() == 0) {
                artist = "";
                album = "";
                elapsed = -1;
                duration = -1;
                titleAt = 0;
            } else if (!nTitle.equals(oldTitle)) {
                titleAt = now;
                if (!hasElapsed) elapsed = 0;
                if (!hasDuration) duration = -1;
            }
        }
        if (hasArtist) artist = nArtist;
        if (hasAlbum) album = nAlbum;
        if (hasApp) app = nApp;
        if (hasDuration) duration = nDuration;
        if (hasElapsed) elapsed = nElapsed;
        if (hasStatus) status = nStatus;
        at = now;
        return true;
    }

    /** 지금 화면에 그릴 값. now는 elapsedRealtime(ms)이거나 같은 시계의 연속 값. */
    public synchronized Snap snap(long now) {
        long limit = status == STATUS_PLAYING ? STALE_PLAYING_MS : STALE_IDLE_MS;
        boolean fresh = at != 0 && now >= at && now - at <= limit;
        boolean active = fresh && title.length() > 0 && status != STATUS_STOPPED;
        boolean playing = status == STATUS_PLAYING || status == STATUS_SEEK_FORWARD || status == STATUS_SEEK_BACKWARD;
        return new Snap(active, playing, status, title, artist, album, app, elapsed, duration, at, titleAt);
    }
}
