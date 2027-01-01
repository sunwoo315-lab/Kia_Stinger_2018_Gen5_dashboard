package com.stinger.dashboard.core;

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;

/**
 * HW301 dongle shim(Route Guidance 브리지)이 UDP 38888로 보내는 HUD 패킷을 풀어 마지막 상태를 들고 있는다.
 *
 * 패킷: "STG1" + BE16 iAP2 메시지 id + BE16 길이 + iAP2 메시지.
 * iAP2 메시지: 0x40 0x40 + BE16 전체 길이 + BE16 id + TLV들.
 * TLV: BE16 길이(4바이트 헤더 포함) + BE16 id + 값. 정수는 빅엔디언(앞의 0은 생략), 글자는 UTF-8.
 *
 * UDP 수신 스레드가 feed()로 넣고 화면 스레드가 snap()으로 읽으므로 공개 메서드는 synchronized다.
 */
public final class Hud {
    public static final int PORT = 38888;
    /** 마지막 패킷 뒤 이만큼 지나면 안내가 끊긴 것으로 보고 창을 숨긴다. */
    public static final long STALE_MS = 60000;

    public static final int MSG_UPDATE = 0x5201, MSG_MANEUVER = 0x5202, MSG_STOP = 0x5203, MSG_LANE = 0x5204;
    /** 0x5201 RouteGuidanceState: 0=경로 없음, 1=경로 있음, 2=도착, 3=불러오는 중, 4=위치 찾는 중, 5=재탐색, 6=경로로 진입 */
    public static final int STATE_NO_ROUTE = 0;
    public static final int TYPE_NOT_SET = 255;

    /** 0x5201/0x5202 거리 단위 */
    public static final int UNIT_KM = 0, UNIT_MILES = 1, UNIT_METERS = 2, UNIT_YARDS = 3, UNIT_FEET = 4;

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** 화면이 한 번에 읽는 값. */
    public static final class Snap {
        public final boolean active;
        public final int routeState;
        /** 다음 회전 종류(0x5202 ManeuverType). 모르면 TYPE_NOT_SET. */
        public final int type;
        /** "300m", "1.2km" 처럼 표시할 거리. 없으면 "". */
        public final String distance;
        /** 표시할 도로명: 회전 뒤 도로 → 지금 도로 → 회전 설명 순서. */
        public final String road;
        /** road가 회전 뒤 도로라서 앞에 화살표를 붙일지. */
        public final boolean nextRoad;
        public final String currentRoad, afterRoad, desc;
        /** 원시 거리/단위(클러스터 TBT 메시지용). distance 문자열과 같은 값을 수치로 보관한다. */
        public final long rawDistance;
        public final int rawUnit;
        /** 0x5201 목적지명(목적지명 TP 전송용). */
        public final String destination;
        public final long at;

        Snap(boolean active, int routeState, int type, String distance, String road, boolean nextRoad,
             String currentRoad, String afterRoad, String desc, long rawDistance, int rawUnit,
             String destination, long at) {
            this.active = active;
            this.routeState = routeState;
            this.type = type;
            this.distance = distance;
            this.road = road;
            this.nextRoad = nextRoad;
            this.currentRoad = currentRoad;
            this.afterRoad = afterRoad;
            this.desc = desc;
            this.rawDistance = rawDistance;
            this.rawUnit = rawUnit;
            this.destination = destination == null ? "" : destination;
            this.at = at;
        }
    }

    private static final class Man {
        int type = TYPE_NOT_SET;
        String desc = "", after = "", distString = "";
        long distance = -1;
        int units = -1;
        boolean hasType, hasDesc, hasAfter, hasDist, hasDistString, hasUnits;
    }

    private int routeState = -1;
    private int maneuverState = -1;
    private int distUnits = -1, distManeuverUnits = -1;
    private long distRemaining = -1, distToManeuver = -1;
    private String currentRoad = "", destination = "", distString = "", distManeuverString = "", sourceName = "";
    private int visibleInApp = -1, laneIndex = -1, laneTotal = -1, laneShowing = -1;
    private int sourceSupports = -1;
    private int[] list = new int[0];
    private int activeIndex = -1;
    private final Map<Integer, Man> mans = new HashMap<Integer, Man>();
    private int lastManIndex = -1;
    private long at;

    /** iAP2 RouteGuidanceUpdate(0x5201)는 바뀐 항목만 담은 델타라, 없는 항목은 앞 값을 그대로 둔다. */
    private static boolean isNumUpdate(int id) {
        switch (id) {
            case 0x0001: case 0x0002: case 0x0005: case 0x0006: case 0x0007: case 0x0009:
            case 0x000A: case 0x000C: case 0x000E: case 0x000F: case 0x0010: case 0x0011:
            case 0x0012: case 0x0014:
                return true;
            default:
                return false;
        }
    }

    private static boolean isNumManeuver(int id) {
        switch (id) {
            case 0x0000: case 0x0001: case 0x0003: case 0x0005: case 0x0007: case 0x0008:
            case 0x0009: case 0x000B: case 0x000C:
                return true;
            default:
                return false;
        }
    }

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

    /** TLV 길이 사슬이 메시지 끝까지 정확히 맞는지. */
    private static boolean chain(byte[] m, int base, int n) {
        int end = base + n, o = base + 6;
        if (n < 6) return false;
        while (o < end) {
            if (o + 4 > end) return false;
            int pl = be16(m, o);
            if (pl < 4 || o + pl > end) return false;
            o += pl;
        }
        return o == end;
    }

    /** UDP 데이터그램 하나("STG1"...)를 풀어 상태에 반영한다. 형식이 틀리면 아무것도 바꾸지 않고 false. */
    public synchronized boolean feed(byte[] pkt, int off, int len, long now) {
        if (pkt == null || off < 0 || len < 8 || off + len > pkt.length) return false;
        if (pkt[off] != 'S' || pkt[off + 1] != 'T' || pkt[off + 2] != 'G' || pkt[off + 3] != '1') return false;
        int id = be16(pkt, off + 4), n = be16(pkt, off + 6);
        if (n < 6 || n != len - 8) return false;
        int b = off + 8;
        if (pkt[b] != 0x40 || pkt[b + 1] != 0x40) return false;
        if (be16(pkt, b + 2) != n || be16(pkt, b + 4) != id) return false;
        if (!chain(pkt, b, n)) return false;
        if (id == MSG_UPDATE) return update(pkt, b, n, now);
        if (id == MSG_MANEUVER) return maneuver(pkt, b, n, now);
        if (id == MSG_LANE) {
            if (routeState > 0) at = now;
            return true;
        }
        if (id == MSG_STOP) {
            clear();
            routeState = STATE_NO_ROUTE;
            at = now;
            return true;
        }
        return false;
    }

    private void clear() {
        maneuverState = -1;
        distUnits = distManeuverUnits = -1;
        distRemaining = distToManeuver = -1;
        currentRoad = destination = distString = distManeuverString = "";
        visibleInApp = laneIndex = laneTotal = laneShowing = -1;
        list = new int[0];
        activeIndex = -1;
        mans.clear();
        lastManIndex = -1;
    }

    private boolean update(byte[] m, int b, int n, long now) {
        int end = b + n;
        int state = -1, supports = -1;
        boolean hasState = false, hasSupports = false;
        String newSource = null;
        // 먼저 값 길이를 모두 검사해, 잘못된 메시지는 하나도 반영하지 않는다.
        for (int o = b + 6; o < end; ) {
            int pl = be16(m, o), id = be16(m, o + 2), vl = pl - 4, vo = o + 4;
            if (isNumUpdate(id) && vl > 8) return false;
            if (id == 0x0001) {
                state = (int) beNum(m, vo, vl);
                hasState = true;
            } else if (id == 0x0014) {
                supports = (int) beNum(m, vo, vl);
                hasSupports = true;
            } else if (id == 0x0013) {
                newSource = beStr(m, vo, vl);
            }
            o += pl;
        }
        if ((hasSupports && supports == 0) || (hasState && state == STATE_NO_ROUTE)) {
            clear();
            routeState = STATE_NO_ROUTE;
            if (hasSupports) sourceSupports = 0;
            at = now;
            return true;
        }
        // 안내 제공자가 바뀌면 앞 제공자의 회전·도로 캐시를 버린다.
        if (newSource != null && newSource.length() > 0 && sourceName.length() > 0 && !newSource.equals(sourceName)) {
            clear();
        }
        if (hasState) routeState = state;
        if (hasSupports) sourceSupports = supports;
        for (int o = b + 6; o < end; ) {
            int pl = be16(m, o), id = be16(m, o + 2), vl = pl - 4, vo = o + 4;
            switch (id) {
                case 0x0002: maneuverState = (int) beNum(m, vo, vl); break;
                case 0x0003: currentRoad = beStr(m, vo, vl); break;
                case 0x0004: destination = beStr(m, vo, vl); break;
                case 0x0007: distRemaining = beNum(m, vo, vl); break;
                case 0x0008: distString = beStr(m, vo, vl); break;
                case 0x0009: distUnits = (int) beNum(m, vo, vl); break;
                case 0x000A: distToManeuver = beNum(m, vo, vl); break;
                case 0x000B: distManeuverString = beStr(m, vo, vl); break;
                case 0x000C: distManeuverUnits = (int) beNum(m, vo, vl); break;
                case 0x000D: {
                    int cnt = vl / 2;
                    int[] a = new int[cnt];
                    for (int i = 0; i < cnt; i++) a[i] = be16(m, vo + i * 2);
                    list = a;
                    activeIndex = cnt > 0 ? a[0] : -1;
                    break;
                }
                case 0x000F: visibleInApp = (int) beNum(m, vo, vl); break;
                case 0x0010: laneIndex = (int) beNum(m, vo, vl); break;
                case 0x0011: laneTotal = (int) beNum(m, vo, vl); break;
                case 0x0012: laneShowing = (int) beNum(m, vo, vl); break;
                case 0x0013: sourceName = beStr(m, vo, vl); break;
                default: break;
            }
            o += pl;
        }
        at = now;
        return true;
    }

    private boolean maneuver(byte[] m, int b, int n, long now) {
        int end = b + n;
        for (int o = b + 6; o < end; ) {
            int pl = be16(m, o), id = be16(m, o + 2), vl = pl - 4;
            if (isNumManeuver(id) && vl > 8) return false;
            o += pl;
        }
        Man d = new Man();
        boolean hasIndex = false;
        int idx = 0;
        for (int o = b + 6; o < end; ) {
            int pl = be16(m, o), id = be16(m, o + 2), vl = pl - 4, vo = o + 4;
            switch (id) {
                case 0x0001: idx = (int) beNum(m, vo, vl); hasIndex = true; break;
                case 0x0002: d.desc = beStr(m, vo, vl); d.hasDesc = true; break;
                case 0x0003: d.type = (int) beNum(m, vo, vl); d.hasType = true; break;
                case 0x0004: d.after = beStr(m, vo, vl); d.hasAfter = true; break;
                case 0x0005: d.distance = beNum(m, vo, vl); d.hasDist = true; break;
                case 0x0006: d.distString = beStr(m, vo, vl); d.hasDistString = true; break;
                case 0x0007: d.units = (int) beNum(m, vo, vl); d.hasUnits = true; break;
                default: break;
            }
            o += pl;
        }
        if (!hasIndex) idx = activeIndex >= 0 ? activeIndex : 0;
        Man t = mans.get(idx);
        if (t == null) {
            t = new Man();
            mans.put(idx, t);
        }
        if (d.hasType) t.type = d.type;
        if (d.hasDesc) t.desc = d.desc;
        if (d.hasAfter) t.after = d.after;
        if (d.hasDist) t.distance = d.distance;
        if (d.hasDistString) t.distString = d.distString;
        if (d.hasUnits) t.units = d.units;
        lastManIndex = idx;
        at = now;
        return true;
    }

    /** 지금 화면에 그릴 값. now는 elapsedRealtime(ms)이거나 같은 시계의 연속 값. */
    public synchronized Snap snap(long now) {
        boolean fresh = at != 0 && now >= at && now - at <= STALE_MS;
        // 3(경로 계산 중), 4(위치 찾는 중)는 아직 안내가 없어서 표시하지 않는다.
        boolean active = fresh && (routeState == 1 || routeState == 2 || routeState == 5 || routeState == 6);
        Man m = activeIndex >= 0 ? mans.get(activeIndex) : null;
        if (m == null && lastManIndex >= 0) m = mans.get(lastManIndex);
        int type = m != null ? m.type : TYPE_NOT_SET;
        long rawDist = -1;
        int rawUnit = -1;
        String dist = distManeuverString;
        if (dist.length() == 0 && distToManeuver >= 0) {
            dist = formatDistance(distToManeuver, distManeuverUnits);
            rawDist = distToManeuver;
            rawUnit = distManeuverUnits;
        }
        if (dist.length() == 0 && m != null) {
            if (m.distString.length() > 0) dist = m.distString;
            else if (m.distance >= 0) {
                dist = formatDistance(m.distance, m.units);
                rawDist = m.distance;
                rawUnit = m.units;
            }
        }
        if (rawDist < 0 && distToManeuver >= 0) {
            rawDist = distToManeuver;
            rawUnit = distManeuverUnits;
        }
        if (rawDist < 0 && m != null && m.distance >= 0) {
            rawDist = m.distance;
            rawUnit = m.units;
        }
        if (rawDist < 0 && distRemaining >= 0) {
            rawDist = distRemaining;
            rawUnit = distUnits;
        }
        if (rawUnit < 0) rawUnit = distManeuverUnits;
        if (rawUnit < 0 && m != null) rawUnit = m.units;
        if (rawUnit < 0) rawUnit = distUnits;
        // iAP2 거리 문자열이 단위 없이 숫자만 오는 경우(예: "7")가 있어 단위 TLV로 단위를 붙인다.
        if (bareNumber(dist)) {
            String suffix = unitSuffix(rawUnit);
            if (suffix.length() > 0) dist = dist + suffix;
        }
        String after = m != null ? m.after : "", desc = m != null ? m.desc : "";
        boolean next = after.length() > 0;
        String road = next ? after : currentRoad.length() > 0 ? currentRoad : desc;
        return new Snap(active, routeState, type, dist, road, next, currentRoad, after, desc, rawDist, rawUnit, destination, at);
    }

    /** "7", "1.5", "1,000"처럼 숫자(소수점·쉼표·공백·앞의 마이너스)만 있는 문자열인지. */
    private static boolean bareNumber(String s) {
        if (s == null || s.length() == 0) return false;
        boolean digit = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') { digit = true; continue; }
            if (c == '.' || c == ',' || c == ' ' || (c == '-' && i == 0)) continue;
            return false;
        }
        return digit;
    }

    private static String unitSuffix(int unit) {
        switch (unit) {
            case UNIT_KM: return "km";
            case UNIT_MILES: return "mi";
            case UNIT_METERS: return "m";
            case UNIT_YARDS: return "yd";
            case UNIT_FEET: return "ft";
            default: return "";
        }
    }

    private static String formatDistance(long v, int unit) {
        if (v < 0) return "";
        switch (unit) {
            case UNIT_KM: return v + "km";
            case UNIT_MILES: return v + "mi";
            case UNIT_METERS:
                if (v >= 1000) return (v / 1000) + "." + ((v % 1000) / 100) + "km";
                return v + "m";
            case UNIT_YARDS: return v + "yd";
            case UNIT_FEET:
                if (v >= 5280) return (v / 5280) + "." + (((v % 5280) * 10) / 5280) + "mi";
                return v + "ft";
            default: return "";
        }
    }
}
