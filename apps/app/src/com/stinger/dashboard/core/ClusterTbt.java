package com.stinger.dashboard.core;

import java.util.Locale;

/**
 * 클러스터 TBT(CanCluPe02Evt / 0x4d1)로 보낼 거리·방향 변환 순수 함수.
 *
 * 클러스터 tbtScale: 0=m, 1=km, 2=mile, 3=feet, 4=yard.
 * 클러스터 tbtDirection: 방향각 코드(0x00 직진, 0x06 우측살짝, 0x0C 우회전, 0x12 우측급,
 *   0x1E 좌측급, 0x24 좌회전, 0x2A 좌측살짝). 2=오른쪽/3=왼쪽이 아니다.
 */
public final class ClusterTbt {
    public static final int SCALE_M = 0, SCALE_KM = 1, SCALE_MI = 2, SCALE_FT = 3, SCALE_YD = 4;

    public static final int DIR_STRAIGHT = 0x00;
    public static final int DIR_SLIGHT_RIGHT = 0x06;
    public static final int DIR_RIGHT = 0x0C;
    public static final int DIR_SHARP_RIGHT = 0x12;
    public static final int DIR_SHARP_LEFT = 0x1E;
    public static final int DIR_LEFT = 0x24;
    public static final int DIR_SLIGHT_LEFT = 0x2A;

    /** 클러스터 거리 필드: 정수부(whole), 소수 한 자리(frac), 단위(scale). */
    public static final class Dist {
        public final int whole, frac, scale;
        public Dist(int whole, int frac, int scale) {
            this.whole = whole;
            this.frac = frac;
            this.scale = scale;
        }
    }

    private ClusterTbt() {}

    private static int clampWhole(long v) {
        return (int) Math.max(0L, Math.min(65535L, v));
    }

    private static int scaleOfUnit(int unit) {
        switch (unit) {
            case Hud.UNIT_KM: return SCALE_KM;
            case Hud.UNIT_MILES: return SCALE_MI;
            case Hud.UNIT_METERS: return SCALE_M;
            case Hud.UNIT_YARDS: return SCALE_YD;
            case Hud.UNIT_FEET: return SCALE_FT;
            default: return SCALE_M;
        }
    }

    /**
     * HUD 표시 거리 문자열("7.8km", "540m", "19km" 등)을 우선 파싱하고,
     * 문자열을 못 쓰면 숫자 거리/단위에서 계산한다.
     * iAP2 숫자 거리는 실제로 미터 값이 오는 경우가 있어(예: 7.8km -> 7800, 단위 TLV는 km)
     * 클러스터에는 미터 기준으로 정규화해서 km는 소수 한 자리로 나눈다.
     */
    public static Dist parseDistance(String text, long raw, int rawUnit) {
        if (text != null) {
            String t = text.trim().toLowerCase(Locale.US);
            int scale = -1, cut = 0;
            if (t.endsWith("km")) { scale = SCALE_KM; cut = 2; }
            else if (t.endsWith("mi")) { scale = SCALE_MI; cut = 2; }
            else if (t.endsWith("ft")) { scale = SCALE_FT; cut = 2; }
            else if (t.endsWith("yd")) { scale = SCALE_YD; cut = 2; }
            else if (t.endsWith("m")) { scale = SCALE_M; cut = 1; }
            if (scale >= 0) {
                String num = t.substring(0, t.length() - cut).trim().replace(",", "");
                int dot = num.indexOf('.');
                String ip = dot >= 0 ? num.substring(0, dot) : num;
                String fp = dot >= 0 ? num.substring(dot + 1) : "";
                if (ip.length() > 0 && ip.length() <= 12) {
                    boolean digits = true;
                    for (int i = 0; i < ip.length(); i++) {
                        char c = ip.charAt(i);
                        if (c < '0' || c > '9') { digits = false; break; }
                    }
                    if (digits) {
                        long whole;
                        try {
                            whole = Long.parseLong(ip);
                        } catch (NumberFormatException e) {
                            whole = 65535L;
                        }
                        int frac = fp.length() > 0 && fp.charAt(0) >= '0' && fp.charAt(0) <= '9' ? fp.charAt(0) - '0' : 0;
                        return new Dist(clampWhole(whole), frac, scale);
                    }
                }
            }
        }
        // 문자열 파싱 실패: 숫자 거리 사용. km 표시 단위라도 실제 숫자는 미터인 경우가 있어 미터로 본다.
        int unit = rawUnit;
        if (unit == Hud.UNIT_KM) unit = Hud.UNIT_METERS;
        int scale = scaleOfUnit(unit);
        if (raw < 0) return new Dist(0, 0, scale);
        if (scale == SCALE_M && raw >= 1000) {
            return new Dist(clampWhole(raw / 1000), (int) ((raw % 1000) / 100), SCALE_KM);
        }
        return new Dist(clampWhole(raw), 0, scale);
    }

    /** 남은 거리(m). */
    public static double toMeters(Dist d) {
        if (d == null) return 0;
        double v = d.whole + d.frac / 10.0;
        switch (d.scale) {
            case SCALE_KM: return v * 1000.0;
            case SCALE_MI: return v * 1609.344;
            case SCALE_FT: return v * 0.3048;
            case SCALE_YD: return v * 0.9144;
            default: return v;
        }
    }

    /** 고속도로 접근 바 범위(1050m)를 쓸지. 도로명에 고속도로/expressway가 있거나 고속도로 램프·전환 회전이면. */
    public static boolean isHighway(String road, int type) {
        String r = road == null ? "" : road.toLowerCase(Locale.US);
        if (r.contains("고속도로") || r.contains("고속") || r.contains("expressway") || r.contains("highway")) return true;
        switch (type) {
            case 22: case 23: case 52: case 53: return true;
            default: return false;
        }
    }

    /**
     * 우측 세로 바(TBT_Bar_Graph_Level) 값 0..10. 다음 회전까지 남은 거리 / 기준거리(일반 350m, 고속도로 1050m)의 비율.
     * 가까울수록 짧아지고 멀면 가득 찬다(0xF는 INVALID라 쓰지 않음).
     */
    public static int barLevel(Dist d, boolean highway) {
        double range = highway ? 1050.0 : 350.0;
        double f = Math.max(0.0, Math.min(1.0, toMeters(d) / range));
        return (int) Math.round(f * 10.0);
    }

    /** iAP2 ManeuverType + 아이콘 분류(1 좌,2 우,3 좌측,4 우측,5 유턴,6 회전교차로,7 도착) -> 클러스터 방향 코드. */
    public static int direction(int type, int kind) {
        switch (type) {
            case 47: return DIR_SHARP_LEFT;
            case 48: return DIR_SHARP_RIGHT;
            case 9: case 49: return DIR_SLIGHT_LEFT;
            case 8: case 50: return DIR_SLIGHT_RIGHT;
            default: break;
        }
        switch (kind) {
            case 1: return DIR_LEFT;
            case 2: return DIR_RIGHT;
            case 3: return DIR_SLIGHT_LEFT;
            case 4: return DIR_SLIGHT_RIGHT;
            case 5: return DIR_LEFT; // 유턴은 좌측 회전 방향 코드 사용
            default: return DIR_STRAIGHT;
        }
    }
}
