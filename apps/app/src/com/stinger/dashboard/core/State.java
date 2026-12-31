package com.stinger.dashboard.core;

import java.util.Properties;

/** 껐다 켜도 남아야 하는 값. 시각은 모두 elapsedRealtime(ms)이고 다시 부팅하면 0부터 센다. */
public final class State {
    // 이번 주행. raw는 식을 곱하기 전 값에 시간(h)을 곱한 것이라, 나중에 곱하기를 고치면 쓴 양도 함께 바뀐다.
    public boolean trip, ended = true;
    public long alive = -1;
    public double offMs, tripMs, tripRaw, tripH, tripKm, tickKm;
    public int tripOdo = -1;
    public boolean ticked;
    /** 이번 주행에서 소모량을 받지 못한 채 달린 거리(km)와, 마지막 소모량 신호 뒤로 달린 거리. 시동 후 연비에서 뺀다. */
    public double gapKm, pendKm;

    // 지금까지 쓴 연료 전체와, 연료량을 넣은 때의 값
    public double lifeRaw, lifeH, leftBase = Double.NaN, leftRaw, leftH;

    public int lastOdo = -1;

    // DPF 재생
    public boolean regenOn;
    public double regenMs, regenFrom = Double.NaN;
    /** 지난번 재생이 시작된 양(g)과, 재생이 끝난 때의 누적 거리. */
    public double startG = Double.NaN;
    public int regenOdo = -1;
    /** 재생 표시가 꺼진 때의 누적 거리. 끝난 것으로 보이지만 아직 60초가 안 됐을 때만 있다. 그 사이 시동을 꺼도 잃지 않게 저장한다. */
    public int regenEnd = -1;

    public int price = 1550;
    /** 주행 기록(CSV)을 남길지. */
    public boolean log = true;
    /** 화면 강조 효과(UI 강화: RPM·부스트·DPF 막대와 숫자 색 강조). 기본은 꺼짐(가벼운 화면). */
    public boolean uiFx;
    /** 자동 화면: 설정을 나가거나 10초 뒤 주행→DPF→에코→타이어를 5초마다 순환. 사용자가 페이지를 고르면 꺼진다. 저장하지 않아 시동을 켤 때마다 꺼진 상태로 시작한다. */
    public boolean autoShow;
    /** 진단용 원문 기록: 엿듣기 중 OBD 원문 줄(obd raw)과 TPMS/연료 ECU 필터 엿보기. 기본 켜짐(연결당 상한 있음). */
    public boolean sniffRaw = true;
    /** 화면 테마(페이지 구성): analyze(분석) / f1 / clock. */
    public String theme = Theme.ANALYZE;

    // 작은 창 위치
    public int naviX = 604, naviY = 350, cpX = 604, cpY = 396;
    // 경로 안내 HUD 창 위치 (내비 / CarPlay·미러링): 상단 표시줄 바로 아래, 왼쪽
    public int hudNaviX = 16, hudNaviY = 52, hudCpX = 16, hudCpY = 8;
    // 노래 정보 창 위치 (내비 / CarPlay·미러링): 상단 표시줄 바로 아래, 오른쪽
    public int mediaNaviX = 416, mediaNaviY = 52, mediaCpX = 416, mediaCpY = 8;

    /** 고른 OBD 어댑터의 블루투스 MAC 주소. 비어 있으면 쓰지 않는다. */
    public String obdMac = "";
    /** 고른 USB OBD 어댑터 ID(`USB:VVVV:PPPP`). 비어 있으면 쓰지 않는다. */
    public String obdUsb = "";

    public void save(Properties p) {
        p.setProperty("trip", trip + "|" + ended + "|" + alive + "|" + offMs + "|" + tripMs + "|" + tripRaw + "|" + tripH + "|" + tripKm + "|" + tickKm + "|" + tripOdo + "|" + ticked);
        p.setProperty("gap", gapKm + "|" + pendKm);
        p.setProperty("life", lifeRaw + "|" + lifeH + "|" + leftBase + "|" + leftRaw + "|" + leftH);
        p.setProperty("odo", "" + lastOdo);
        p.setProperty("regen", regenOn + "|" + regenMs + "|" + regenFrom + "|" + startG + "|" + regenOdo);
        p.setProperty("regenEnd", "" + regenEnd);
        p.setProperty("price", "" + price);
        p.setProperty("log", "" + log);
        p.setProperty("uifx", "" + uiFx);
        p.setProperty("sniffraw", "" + sniffRaw);
        p.setProperty("theme", theme == null ? Theme.ANALYZE : theme);
        p.setProperty("window", naviX + "|" + naviY + "|" + cpX + "|" + cpY);
        p.setProperty("hudwin", hudNaviX + "|" + hudNaviY + "|" + hudCpX + "|" + hudCpY);
        p.setProperty("mediawin", mediaNaviX + "|" + mediaNaviY + "|" + mediaCpX + "|" + mediaCpY);
        p.setProperty("obd", obdMac == null ? "" : obdMac);
        p.setProperty("obdusb", obdUsb == null ? "" : obdUsb);
    }

    /** 묶음마다 따로 읽어, 하나가 깨져도 나머지는 살린다. */
    public static State load(Properties p) {
        State s = new State();
        try {
            String[] a = part(p, "trip", 11);
            State n = new State();
            n.trip = Boolean.parseBoolean(a[0]);
            n.ended = Boolean.parseBoolean(a[1]);
            n.alive = Long.parseLong(a[2]);
            n.offMs = num(a[3]);
            n.tripMs = num(a[4]);
            n.tripRaw = num(a[5]);
            n.tripH = num(a[6]);
            n.tripKm = num(a[7]);
            n.tickKm = num(a[8]);
            n.tripOdo = Integer.parseInt(a[9]);
            n.ticked = Boolean.parseBoolean(a[10]);
            s = n;
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            String[] a = part(p, "gap", 2);
            double g = num(a[0]), w = num(a[1]);
            s.gapKm = g;
            s.pendKm = w;
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            String[] a = part(p, "life", 5);
            double r = num(a[0]), h = num(a[1]), b = finite(a[2], true), lr = num(a[3]), lh = num(a[4]);
            s.lifeRaw = r;
            s.lifeH = h;
            s.leftBase = b;
            s.leftRaw = lr;
            s.leftH = lh;
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            s.lastOdo = Integer.parseInt(part(p, "odo", 1)[0]);
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            String[] a = part(p, "regen", 5);
            double ms = num(a[1]), from = finite(a[2], true), g = finite(a[3], true);
            int o = Integer.parseInt(a[4]);
            s.regenOn = Boolean.parseBoolean(a[0]);
            s.regenMs = ms;
            s.regenFrom = from;
            s.startG = g;
            s.regenOdo = o;
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            s.regenEnd = Integer.parseInt(part(p, "regenEnd", 1)[0]);
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            int v = Integer.parseInt(part(p, "price", 1)[0]);
            if (v >= 100 && v <= 9999) s.price = v;
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        s.log = !"false".equals(p.getProperty("log"));
        s.uiFx = "true".equals(p.getProperty("uifx"));
        s.sniffRaw = !"false".equals(p.getProperty("sniffraw"));
        String th = p.getProperty("theme");
        s.theme = Theme.KEYS[Theme.index(th)];
        try {
            String[] a = part(p, "window", 4);
            int[] v = new int[4];
            int[] hi = {799, 479, 799, 479};
            for (int i = 0; i < 4; i++) v[i] = Cfg.clamp(Integer.parseInt(a[i]), 0, hi[i]);
            s.naviX = v[0];
            s.naviY = v[1];
            s.cpX = v[2];
            s.cpY = v[3];
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            String[] a = part(p, "hudwin", 4);
            int[] v = new int[4];
            int[] hi = {799, 479, 799, 479};
            for (int i = 0; i < 4; i++) v[i] = Cfg.clamp(Integer.parseInt(a[i]), 0, hi[i]);
            s.hudNaviX = v[0];
            s.hudNaviY = v[1];
            s.hudCpX = v[2];
            s.hudCpY = v[3];
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        try {
            String[] a = part(p, "mediawin", 4);
            int[] v = new int[4];
            int[] hi = {799, 479, 799, 479};
            for (int i = 0; i < 4; i++) v[i] = Cfg.clamp(Integer.parseInt(a[i]), 0, hi[i]);
            s.mediaNaviX = v[0];
            s.mediaNaviY = v[1];
            s.mediaCpX = v[2];
            s.mediaCpY = v[3];
        } catch (RuntimeException e) {
            // 처음 값으로 둔다
        }
        String mac = p.getProperty("obd");
        if (mac != null) {
            mac = mac.trim().toUpperCase(java.util.Locale.US);
            if (mac.matches("[0-9A-F]{2}(:[0-9A-F]{2}){5}")) s.obdMac = mac;
        }
        String usb = p.getProperty("obdusb");
        if (usb != null) {
            usb = usb.trim().toUpperCase(java.util.Locale.US);
            if (usb.matches("USB:[0-9A-F]{4}:[0-9A-F]{4}")) s.obdUsb = usb;
        }
        return s;
    }

    private static String[] part(Properties p, String key, int n) {
        String v = p.getProperty(key);
        if (v == null) throw new IllegalArgumentException(key);
        String[] a = v.split("\\|");
        if (a.length != n) throw new IllegalArgumentException(key);
        return a;
    }

    /** 시간·거리·연료량처럼 음수가 될 수 없는 값. NaN/Infinity/음수는 깨진 저장값으로 본다. */
    private static double num(String s) {
        double v = Double.parseDouble(s);
        if (Double.isNaN(v) || Double.isInfinite(v) || v < 0) throw new IllegalArgumentException(s);
        return v;
    }

    /** NaN을 정상 센티널로 쓰는 값(leftBase, regenFrom, startG). Infinity와 음수는 거부한다. */
    private static double finite(String s, boolean nanOk) {
        double v = Double.parseDouble(s);
        if (Double.isInfinite(v) || (!nanOk && Double.isNaN(v)) || v < 0) throw new IllegalArgumentException(s);
        return v;
    }
}
