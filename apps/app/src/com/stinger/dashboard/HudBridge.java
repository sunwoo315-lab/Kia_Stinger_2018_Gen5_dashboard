package com.stinger.dashboard;

import android.content.Context;
import android.util.Log;

import com.stinger.dashboard.core.Hud;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.Charset;

/**
 * CarPlay HUD(iAP2 RouteGuidance) 상태를 순정 내비와 같은 클러스터 TBT 메시지로 변환해
 * MICOM/클러스터(HUD)로 보낸다.
 *
 *  - CanCluPe02Evt (IVI 0x4d1): 턴 표시 타입/방향/남은 거리/스케일
 *  - CanHuCluTpRx (IVI 0x4e0, CAN TP 0x49b): 턴/도로명, 목적지명 UTF-16LE
 *
 * IVI 프레임워크 클래스는 컴파일 의존성을 피하기 위해 리플렉션으로 사용한다.
 * 서비스/권한이 없으면 예외를 삼키고 로그만 남긴다.
 */
final class HudBridge {
    private static final String TAG = "StingerDash";
    private static final Charset UTF16LE = Charset.forName("UTF-16LE");

    private static final int CAN_TP_ID = 0x49b;
    private static final int DISPLAY_NO_SYMBOL = 0;
    private static final int DISPLAY_ARRIVED = 3;
    private static final int DISPLAY_NEAR_DESTINATION = 4;
    private static final int DISPLAY_FOLLOW_STREET = 11;
    private static final int DISPLAY_TURN = 13;
    private static final int DISPLAY_ROUNDABOUT_RIGHT = 27;
    private static final int DISPLAY_U_TURN = 31;

    private final Context ctx;
    private final HudLog log;

    private boolean tried, ready, loggedFail;
    private Object manager;
    private Method send;
    private Constructor<?> newPe02, newTpRx;

    private String lastD1Key = "", lastTurn = "", lastDest = "";
    private long lastD1At;
    private boolean wasActive;

    HudBridge(Context c, HudLog log) {
        this.ctx = c.getApplicationContext();
        this.log = log;
    }

    /** Hud.Snap을 클러스터/HUD로 보낸다. UDP 스레드에서 호출된다. */
    synchronized void onSnap(Hud.Snap s, long now) {
        if (s == null) return;
        if (!ensureInit()) return;
        try {
            if (!s.active) {
                if (wasActive) {
                    sendD1(DISPLAY_NO_SYMBOL, 0, 0, 0, 0);
                    sendTurnText("");
                    sendDestText("");
                    log.bridge("clear");
                    wasActive = false;
                    lastD1Key = "";
                }
                return;
            }

            int kind = iconKind(s.type);
            int display = displayType(s, kind);
            int direction = direction(s.type, kind);
            int scale = unitToScale(s.rawUnit);
            long raw = s.rawDistance;
            int whole = 0, frac = 0;
            if (raw >= 0) {
                // 클러스터 필드는 정수부(16bit)+소수 1자리(4bit)다. iAP2 값은 정수 단위이므로 소수는 0.
                if (scale == 0 && raw > 65535) { // 미터가 너무 크면 km로 환산
                    scale = 1;
                    raw = (raw + 500) / 1000;
                }
                whole = (int) Math.min(65535L, Math.max(0L, raw));
            }
            String key = display + "|" + direction + "|" + whole + "|" + frac + "|" + scale + "|" + s.routeState;
            boolean changed = !key.equals(lastD1Key);
            if (changed || now - lastD1At >= 1000) {
                sendD1(display, direction, whole, frac, scale);
                lastD1Key = key;
                lastD1At = now;
                if (!wasActive || changed) {
                    log.bridge("d1 active=1 route=" + s.routeState + " type=" + s.type +
                        " display=" + display + " dir=" + direction + " dist=" + whole + "." + frac +
                        " scale=" + scale + " road=" + oneLine(s.road) + " dest=" + oneLine(s.destination));
                }
            }
            wasActive = true;

            String turn = s.road != null ? s.road.trim() : "";
            if (turn.length() == 0) turn = s.desc != null ? s.desc.trim() : "";
            if (turn.length() > 0) sendTurnText(turn);
            String dest = s.destination != null ? s.destination.trim() : "";
            if (dest.length() > 0) sendDestText(dest);
        } catch (Throwable t) {
            fail("onSnap", t);
        }
    }

    private int displayType(Hud.Snap s, int kind) {
        if (s.routeState == 2) return DISPLAY_ARRIVED; // 도착
        switch (kind) {
            case 5: return DISPLAY_U_TURN;
            case 6: return DISPLAY_ROUNDABOUT_RIGHT;
            case 7: return DISPLAY_NEAR_DESTINATION;
            case 1: case 2: case 3: case 4: return DISPLAY_TURN;
            default: return DISPLAY_FOLLOW_STREET;
        }
    }

    /**
     * iAP2 ManeuverType을 클러스터 tbtDirection으로 변환.
     * 클러스터 턴 코드표는 아직 실차 미검증이라, 우선 HuNaviP00/CanHuScc01의
     * NextTurnType(0 DEFAULT, 1 STRAIGHT, 2 RIGHT, 3 LEFT, 6 U_TURN, 11 ROTARY_ENTRY)을 사용한다.
     */
    private static int direction(int type, int kind) {
        switch (kind) {
            case 1: return 3;  // left
            case 2: return 2;  // right
            case 3: return 1;  // slight left -> straight (초기값)
            case 4: return 1;  // slight right -> straight (초기값)
            case 5: return 6;  // U-turn
            case 6: return 11; // rotary
            case 7: return 0;  // destination
            default: return 1; // straight/default
        }
    }

    /** HudWindow.iconKind와 동일한 iAP2 ManeuverType 분류. */
    private static int iconKind(int t) {
        switch (t) {
            case 1: case 13: case 20: case 22: case 47: case 52: return 1;
            case 2: case 14: case 21: case 23: case 48: case 53: return 2;
            case 9: case 49: return 3;
            case 8: case 50: return 4;
            case 4: case 18: case 19: case 26: return 5;
            case 6: case 7:
            case 28: case 29: case 30: case 31: case 32: case 33: case 34: case 35: case 36: case 37:
            case 38: case 39: case 40: case 41: case 42: case 43: case 44: case 45: case 46: return 6;
            case 10: case 12: case 24: case 25: case 27: return 7;
            default: return 0;
        }
    }

    /** iAP2 UNIT_*(0 km,1 mile,2 m,3 yard,4 feet) -> 클러스터 tbtScale(0 m,1 km,2 mile,3 feet,4 yard) */
    private static int unitToScale(int u) {
        switch (u) {
            case Hud.UNIT_KM: return 1;
            case Hud.UNIT_MILES: return 2;
            case Hud.UNIT_METERS: return 0;
            case Hud.UNIT_YARDS: return 4;
            case Hud.UNIT_FEET: return 3;
            default: return 0;
        }
    }

    private void sendD1(int display, int direction, int whole, int frac, int scale) throws Exception {
        Object m = newPe02.newInstance();
        setInt(m, "setTbtDisplayType", display);
        setInt(m, "setTbtSideStreet", 0xFFFF);
        setInt(m, "setTbtDirection", direction);
        setInt(m, "setTbtDistanceTurnPoint", whole);
        setInt(m, "setTbtDistanceToTurnPoint", frac);
        setInt(m, "setTbtCombinedSideStreet", 0);
        setInt(m, "setTbtScale", scale);
        setInt(m, "setTbtBarGraphLevel", 0);
        send.invoke(manager, m);
    }

    private void sendTurnText(String text) throws Exception {
        String t = oneText(text);
        if (t.equals(lastTurn)) return;
        byte[] tp = tpText(0xF0, t);
        sendTp(tp);
        lastTurn = t;
        log.bridge("tp turn=" + oneLine(t));
    }

    private void sendDestText(String text) throws Exception {
        String t = oneText(text);
        if (t.equals(lastDest)) return;
        byte[] textBytes = t.getBytes(UTF16LE);
        if (textBytes.length > 250) {
            int maxChars = 120;
            t = t.length() > maxChars ? t.substring(0, maxChars) : t;
            textBytes = t.getBytes(UTF16LE);
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0xF4);
        o.write(0); // destination index 0
        if (textBytes.length > 0) {
            o.write(textBytes, 0, textBytes.length);
        } else {
            o.write(0); // F4 00 00 clear
        }
        sendTp(o.toByteArray());
        lastDest = t;
        log.bridge("tp dest=" + oneLine(t));
    }

    private static byte[] tpText(int prefix, String text) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(prefix);
        if (text.length() > 0) {
            String t = text;
            byte[] b = t.getBytes(UTF16LE);
            if (b.length > 252) {
                t = t.substring(0, Math.min(t.length(), 120));
                b = t.getBytes(UTF16LE);
            }
            o.write(b, 0, b.length);
        } else {
            if (prefix == 0xF0) {
                o.write(0); o.write(0);
            } else { // dest clear: F4 00 00
                o.write(0); o.write(0);
            }
        }
        return o.toByteArray();
    }

    private void sendTp(byte[] data) throws Exception {
        Object m = newTpRx.newInstance();
        setInt(m, "setCanTpId", CAN_TP_ID);
        Method set = m.getClass().getMethod("setTpData", byte[].class);
        set.invoke(m, data);
        send.invoke(manager, m);
    }

    private static void setInt(Object o, String name, int v) throws Exception {
        o.getClass().getMethod(name, int.class).invoke(o, v);
    }

    private boolean ensureInit() {
        if (tried) return ready;
        tried = true;
        try {
            Class<?> cMgr = Class.forName("com.lge.ivi.IVIMessageManager");
            Class<?> cMsg = Class.forName("com.lge.ivi.IVIMessage");
            Class<?> cPe02 = Class.forName("com.lge.ivi.message.CanCluPe02Evt");
            Class<?> cTp = Class.forName("com.lge.ivi.message.CanHuCluTpRx");
            Method getInstance = cMgr.getMethod("getInstance", Context.class);
            send = cMgr.getMethod("send", cMsg);
            newPe02 = cPe02.getConstructor();
            newTpRx = cTp.getConstructor();
            manager = getInstance.invoke(null, ctx);
            ready = manager != null;
            if (ready) log.bridge("IVIMessageManager ready");
            else fail("manager null", null);
        } catch (Throwable t) {
            ready = false;
            fail("init", t);
        }
        return ready;
    }

    private void fail(String where, Throwable t) {
        String s = where + ": " + (t == null ? "unknown" : t.toString());
        Log.w(TAG, "hud bridge " + s);
        if (!loggedFail) {
            loggedFail = true;
            log.bridge("FAIL " + s);
        }
    }

    private static String oneText(String s) {
        if (s == null) return "";
        String t = s.trim();
        return "-".equals(t) ? "" : t;
    }

    private static String oneLine(String s) {
        String t = oneText(s).replace('\n', ' ').replace('\r', ' ');
        return t.length() > 80 ? t.substring(0, 80) : t;
    }
}
