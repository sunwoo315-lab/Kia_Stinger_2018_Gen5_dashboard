import com.stinger.dashboard.core.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;

/** PC에서 도는 계산 시험. 예시 신호와 기대값은 ui-mockup.html의 네 상태에서 가져왔다. */
public class CoreTest {
    static int bad, n;

    static void eq(String what, double want, double got) {
        n++;
        if (Double.isNaN(want) ? !Double.isNaN(got) : Double.isNaN(got) || Math.abs(want - got) > 1e-6) fail(what, "" + want, "" + got);
    }

    static void near(String what, double want, double got, double tol) {
        n++;
        if (Double.isNaN(got) || Math.abs(want - got) > tol) fail(what, want + " ±" + tol, "" + got);
    }

    static void is(String what, Object want, Object got) {
        n++;
        if (want == null ? got != null : !want.equals(got)) fail(what, "" + want, "" + got);
    }

    static void fail(String what, String want, String got) {
        bad++;
        System.out.println("FAIL " + what + ": want " + want + ", got " + got);
    }

    static byte[] b(String s) {
        String[] a = s.split(" ");
        byte[] d = new byte[a.length];
        for (int i = 0; i < d.length; i++) d[i] = (byte) Integer.parseInt(a[i], 16);
        return d;
    }

    static final String SAME = "545:E0 00 1A 00 80 00 00 00,593:00 01 24 24 25 25 00 00,549:46 82 56 A4 1F 20 5C 00,";
    static final String OK = SAME + "316:0D 3A E8 1C 2F 14 48 81,329:40 B5 80 11 20 28 1F 16,547:7D 1F 69 3C 00 80 00 00,111:00 45 80 22 79 E8 1C 05,112:20 05 00 00 00 00 10 00,492:00 52 00 08 17 03 3E 10,200:5D 00 5A 00 00 00 00 00,5D7:23 00 23 0A 80 01 48 F2,84ED:48 0C D9 74 00 00 00 00,8611:01 48 00 00 00 00 00 00,8610:05 C4 03 48 00 07 76 07 6D 0B 1F,84D7:15 01 03 00 00 00 20 00,84D5:31 57 00 00 00 00 08 00";
    static final String REGEN = SAME + "316:0D 3A C8 19 2F 14 48 81,329:40 B9 80 11 20 28 1F 16,547:7D 1F 6D 3C 00 80 00 00,111:00 45 80 22 7C C8 19 04,112:20 05 00 00 00 00 10 00,492:00 25 00 08 23 01 3E 10,200:6F 00 5A 00 00 00 00 00,5D7:21 40 1C 47 20 01 48 F2,84ED:3A 0C D9 74 00 00 00 00,8611:01 3A 00 00 00 00 00 00,8610:05 C4 03 3A 00 07 76 07 6D 0B 1F,84D7:15 01 03 00 00 00 20 00,84D5:31 57 00 00 00 00 08 00";
    static final String STOP = SAME + "316:0D 3A 30 0C 2F 14 48 81,329:40 B5 80 11 20 28 1F 16,547:7D 1F 6C 3C 00 80 00 00,111:00 40 80 22 76 30 0C 04,112:20 00 00 00 00 00 10 00,492:00 2D 00 08 17 00 3E 10,200:0F 00 5A 00 00 00 00 00,5D7:23 00 23 00 00 01 48 F2,84ED:00 0C D9 74 00 00 00 00,8611:01 00 00 00 00 00 00 00,8610:05 E4 43 00 00 07 76 07 6D 0B 1F,84D7:10 01 03 00 00 00 20 00,84D5:31 57 00 00 00 00 08 00";

    /** v3.0: 0x492 재생 표시는 직접 골랐을 때만 쓴다. 예시 신호로 재생 기록을 시험하려고 고른다. */
    static void lamp(Model m) {
        m.cfg.get("regen").use(Items.ALL.get("regen"), "0x492");
    }

    static void feed(Model m, String set, long t) {
        lamp(m);
        for (String f : set.split(",")) {
            String[] a = f.split(":");
            m.frame(Integer.parseInt(a[0], 16), b(a[1]), t);
        }
    }

    static byte[] odoSpeed(int kmh, int odo) {
        odo = odo * 10 + 9;
        return new byte[] {(byte) kmh, (byte) (odo >> 16), (byte) (odo >> 8), (byte) odo, 0, 0, 0, 0};
    }

    /** 실차에서 온 PERIODIC_AVN_STATUS의 모양. */
    static byte[] avn(int kmh, boolean engine) {
        return new byte[] {5, (byte) (engine ? 0xC4 : 0x44), (byte) (kmh > 0 ? 3 : 0x43), (byte) kmh, 0, 7, 0x76, 7, 0x6D, 0x0B, 0x1F};
    }

    static byte[] odo5d7(int odo) {
        return new byte[] {0x23, 0, 0x23, 0, 0, (byte) (odo >> 16), (byte) (odo >> 8), (byte) odo};
    }

    static byte[] le(int v) {
        return new byte[] {(byte) v, (byte) (v >> 8), 0, 0, 0, 0, 0, 0};
    }

    static byte[] rpm(int v) {
        int r = v * 4;
        return new byte[] {0, 0, (byte) r, (byte) (r >> 8), 0, 0, 0, 0};
    }

    static byte[] ems19(int soot, int regen) {
        return new byte[] {0, 0x52, 0, 8, (byte) soot, (byte) regen, 0, 0};
    }

    /** OBD 22ED94 답: b7 = DPF 잔량(0.38824 g 단위). v2.9부터 DPF 잔량의 CAN 후보가 없어 이 답으로 넣는다. */
    static byte[] obdSoot(int soot625) {
        byte[] d = new byte[8];
        d[7] = (byte) Math.round(soot625 * .625 / .38824);
        return d;
    }

    static void check(Model m, String name, String[] ids, double[] want) {
        for (int i = 0; i < ids.length; i++) {
            Item it = Items.ALL.get(ids[i]);
            String s = Fmt.dec(want[i], it.dec), g = Double.isNaN(m.shown(ids[i])) ? "—" : Fmt.dec(m.shown(ids[i]), it.dec);
            is(name + " " + ids[i], s, g);
        }
    }

    static double alt(Model m, String id, int src) {
        Item i = Items.ALL.get(id);
        Cfg c = Cfg.def(i);
        c.use(i, i.src[src].key);
        return m.shown(i, c);
    }

    static void formulas() {
        String[] ids = {"rpm", "spd", "num", "cool", "atf", "boost", "flow", "dte", "odo", "iat", "tp0", "tp1", "tp2", "tp3", "bv", "ba", "bs", "bt", "bh", "baro", "out"};
        Model m = new Model();
        m.month = 24324;
        feed(m, OK, 1000);
        check(m, "ok", ids, new double[] {1850, 72, 5, 88, 81, -.84, 4.3, 560, 84210, 31, 36, 36, 37, 37, 14.1, 6.5, 86, 24, 92, 1013, 9});
        is("ok gear", "D5", m.gear());
        is("ok lock", "ON", m.text("lock"));
        eq("ok regen (3 = 값 없음)", Double.NaN, m.shown("regen"));
        is("ok boost text", "−0.84", m.text("boost"));
        near("ok boost LG", -.84, alt(m, "boost", 1), .005);
        near("ok cluster average", 14, alt(m, "avg", 0), 1e-9);
        eq("ok odo 84ED", 84210, alt(m, "odo", 1));
        eq("ok speed 8611", 72, alt(m, "spd", 1));
        eq("ok lever 111", 3, alt(m, "lev", 2));
        eq("diag only", Double.NaN, m.shown("dt"));
        feed(m, REGEN, 1200);
        check(m, "regen", ids, new double[] {1650, 58, 5, 91, 84, -.84, 5.1, 532, 84210, 34, 36, 36, 37, 37, 14.1, 6.5, 86, 24, 92, 1013, 9});
        eq("regen on", 1, m.shown("regen"));
        is("regen lock", "OFF", m.text("lock"));
        is("regen boost text", "−0.84", m.text("boost"));
        near("regen cluster average", 11.3, alt(m, "avg", 0), 1e-9);
        feed(m, STOP, 1400);
        check(m, "stop", ids, new double[] {780, 0, 0, 88, 78, -.84, .7, 560, 84210, 33, 36, 36, 37, 37, 14.1, 6.5, 86, 24, 92, 1013, 9});
        is("stop gear", "P", m.gear());
        is("parked", true, m.parked());
        eq("regen off", 0, m.shown("regen"));

        // 신호가 끊기면 빠른 값은 2.5초, 느린 값은 60초 뒤 "—"
        m.tick(3800);
        eq("rpm fresh", 780, m.shown("rpm"));
        m.tick(3901);
        eq("rpm stale", Double.NaN, m.shown("rpm"));
        eq("coolant kept", 87.75, m.shown("cool"));
        is("coolant not dim", false, m.dim("cool"));
        m.tick(31500);
        is("coolant dim", true, m.dim("cool"));
        m.tick(61401);
        eq("coolant stale", Double.NaN, m.shown("cool"));

        // 값 없음 표시
        long t = 70000;
        m.frame(0x593, b("00 00 FF FF FF FF 00 00"), t);
        eq("tyre before report", Double.NaN, m.shown("tp0"));
        m.frame(0x593, b("00 09 32 32 32 32 00 00"), t);
        near("tyre in kPa steps", 36.26, m.shown("tp0"), .01);
        m.frame(0x329, b("40 FF 80 11 20 28 1F 16"), t);
        eq("coolant none", Double.NaN, m.shown("cool"));
        m.frame(0x492, b("00 FF 00 FF FF 03 3E 10"), t);
        eq("boost none", Double.NaN, m.shown("boost"));
        eq("soot none", Double.NaN, m.shown("soot"));
        m.frame(0x200, b("FF FF 00 00 00 00 00 00"), t);
        eq("flow none", Double.NaN, m.shown("flow"));
        m.frame(0x549, b("46 82 00 00 00 00 5C 00"), t);
        eq("battery nonsense", Double.NaN, m.shown("bv"));
        m.frame(0x5D7, b("FF F0 FF C0 00 00 00 00"), t);
        eq("dte none", Double.NaN, m.shown("dte"));
        eq("odo zero", Double.NaN, m.shown("odo"));
        m.frame(0x316, b("00 01"), t);
        eq("short frame", Double.NaN, m.shown("rpm"));
        m.frame(0x84D7, b("1A 01 03 00 00 00 20 00"), t);
        m.frame(0x112, b("20 03 00 00 00 00 10 00"), t);
        is("unknown lever shows the gear", "3", m.gear());
        // 드라이브 모드: 0x84FA 바이트7 상위 니블. 실차 정차 캡처 "04 00 00 00 00 00 01 50" → 코드 5
        m.frame(0x84FA, b("04 00 00 00 00 00 01 50"), t);
        eq("drive mode byte7 상위 니블", 5, m.shown("drive"));
        m.frame(0x84FA, b("00 00 00 00 00 00 01 20"), t);
        eq("drive mode 바뀜", 2, m.shown("drive"));
    }

    /** 0.1초마다 신호를 주며 seconds초 달린다. odo는 실제 거리의 정수 부분. */
    static double[] drive(Model m, long t, int seconds, int kmh, int rpm, int flow, double km, int soot, int regen, boolean speed) {
        lamp(m);
        for (int i = 0; i < seconds * 10; i++) {
            t += 100;
            km += kmh / 36000.0;
            m.frame(0x316, rpm(rpm), t);
            m.frame(0x200, le(flow), t);
            if (speed) {
                m.frame(0x84ED, odoSpeed(kmh, (int) km), t);
                m.frame(0x8610, avn(kmh, rpm > 0), t);
            }
            if (i % 2 == 0) {
                m.frame(0x492, ems19(soot, regen), t);
                m.frame(Obd.SOOT, obdSoot(soot), t);
                m.frame(0x5D7, odo5d7((int) km), t);
            }
            if (i % 25 == 0) for (int k = 0; k < 10; k++) m.tick(t);   // 같은 시각에 여러 번 불려도 더해지지 않아야 한다
            if (i % 2 == 1) m.tick(t);
        }
        return new double[] {t, km};
    }

    static void trip() {
        Model m = new Model();
        double[] p = {5000, 84210.3};
        // 60 km/h, 100 × 0.04608 = 4.608 L/h로 30분
        p = drive(m, (long) p[0], 1800, 60, 1800, 100, p[1], 23, 0, true);
        near("trip km", 30, m.shown("dist"), .05);
        near("trip litres", 2.304, m.shown("used"), .003);
        near("trip economy", 13.02, m.shown("eco"), .05);
        near("cluster average is its own item", 14.0, m.shown("avg"), 1e-6);
        near("trip minutes", 30, m.shown("time") / 60000, .02);
        near("2-min bars", 60 / 4.608, m.bins[Model.BINS - 1], .01);
        near("cost", 2.304 * 1550, m.cost(), 5);
        is("not parked", false, m.parked());

        // 남은 연료
        m.setLeft(50);
        p = drive(m, (long) p[0], 600, 60, 1800, 100, p[1], 23, 0, true);
        near("fuel left", 50 - .768, m.shown("left"), .002);

        // 곱하기를 두 배로 고치면 지금까지 쓴 양도 두 배
        double before = m.shown("used");
        m.cfg.get("flow").mul *= 2;
        near("rescaled used", before * 2, m.shown("used"), 1e-6);
        m.cfg.get("flow").mul /= 2;

        // 신호 대기: 엔진이 2분 꺼졌다 켜져도 같은 주행
        double km = m.shown("dist");
        p = drive(m, (long) p[0], 120, 0, 0, 0, p[1], 23, 0, true);
        eq("standing bar", 0, m.bins[Model.BINS - 1]);
        p = drive(m, (long) p[0], 60, 60, 1800, 100, p[1], 23, 0, true);
        near("same trip after auto stop", km + 1, m.shown("dist"), .05);

        // 발을 떼면 연료 0 → 막대는 끝까지
        p = drive(m, (long) p[0], 6, 60, 1500, 0, p[1], 23, 0, true);
        eq("fuel cut bar", Model.ECO_TOP, m.bins[Model.BINS - 1]);

        // 저장했다 읽어도 이어진다
        Properties q = roundTrip(m.save());
        Model r = new Model();
        r.load(q);
        double u = m.shown("used"), d = m.shown("dist");
        double[] p2 = drive(r, (long) p[0], 1, 0, 800, 0, p[1], 23, 0, true);
        near("restored used", u, r.shown("used"), .001);
        near("restored dist", d, r.shown("dist"), .01);
        near("restored left", m.shown("left"), r.shown("left"), .001);

        // 시동을 끄고 2분 뒤 다시 걸면 새 주행, 남은 연료는 그대로
        double left = r.shown("left");
        p2 = drive(r, (long) p2[0] + 120000, 60, 60, 1800, 100, p2[1], 23, 0, true);
        near("new trip km", 1, r.shown("dist"), .05);
        near("left carries over", left - .0768, r.shown("left"), .002);

        // 다시 부팅해 시각이 0부터 시작해도 새 주행
        Model z = new Model();
        z.load(roundTrip(r.save()));
        p2 = drive(z, 20000, 60, 60, 1800, 100, p2[1], 23, 0, true);
        near("after reboot", 1, z.shown("dist"), .05);

        // 엔진이 5분 넘게 멈춰 있으면 다음 시동부터 새 주행
        p2 = drive(z, (long) p2[0], 320, 0, 0, 0, p2[1], 23, 0, true);
        p2 = drive(z, (long) p2[0], 60, 60, 1800, 100, p2[1], 23, 0, true);
        near("after a long stop", 1, z.shown("dist"), .05);

        // 속도가 안 와도 누적 거리로 센다 (1 km 안쪽 오차)
        Model o = new Model();
        double[] p3 = drive(o, 5000, 600, 60, 1800, 100, 1000.5, 23, 0, false);
        near("no speed", 10, o.shown("dist"), 1.01);
        eq("no speed value", Double.NaN, o.shown("spd"));

        // 처음 시동 전에는 0이 아니라 값 없음
        Model e = new Model();
        drive(e, 5000, 5, 0, 0, 0, 1000, 23, 0, true);
        eq("no trip yet", Double.NaN, e.shown("used"));
        eq("no trip dist", Double.NaN, e.shown("dist"));
        eq("left not entered", Double.NaN, e.shown("left"));
    }

    static void regen() {
        Model m = new Model();
        double[] p = {5000, 50000.2};
        p = drive(m, (long) p[0], 60, 60, 1800, 100, p[1], 35, 0, true);
        eq("no record yet", Double.NaN, m.shown("km"));
        p = drive(m, (long) p[0], 300, 60, 1800, 150, p[1], 35, 1, true);
        is("regen on", true, m.s.regenOn);
        near("start soot", 56 * .38824, m.s.startG, 1e-9);   // 35×0.625 g → OBD raw 56 (v2.9)
        // 12초 꺼졌다 켜진 것은 끝난 것이 아니다
        p = drive(m, (long) p[0], 12, 0, 800, 150, p[1], 25, 0, true);
        p = drive(m, (long) p[0], 300, 60, 1800, 150, p[1], 20, 1, true);
        eq("pause is not the end", Double.NaN, m.shown("km"));
        int end = (int) p[1];
        p = drive(m, (long) p[0], 660, 60, 1800, 100, p[1], 8, 0, true);
        is("regen off", false, m.s.regenOn);
        eq("counted from where it went off", (int) p[1] - end, m.shown("km"));
        near("about 11 km", 11, m.shown("km"), 1);

        // 재생 중에 시동을 끄면 기록하지 않는다
        int rec = m.s.regenOdo;
        p = drive(m, (long) p[0], 300, 60, 1800, 150, p[1], 35, 1, true);
        p = drive(m, (long) p[0], 2, 0, 0, 0, p[1], 35, 0, true);
        p = drive(m, (long) p[0] + 600000, 120, 60, 1800, 100, p[1], 30, 0, true);
        eq("interrupted", rec, m.s.regenOdo);
        is("interrupted off", false, m.s.regenOn);

        // 신호가 끊기면 재생 표시만 꺼지고 기록은 그대로
        p = drive(m, (long) p[0], 120, 60, 1800, 150, p[1], 35, 1, true);
        m.tick((long) p[0] + 61000);
        eq("regen unknown", Double.NaN, m.shown("regen"));
        eq("record kept", rec, m.s.regenOdo);
        is("still open", true, m.s.regenOn);

        // 잔량을 확인한 뒤에는 줄지 않은 재생을 끝난 것으로 세지 않는다
        m.cfg.get("soot").ok = true;
        p = drive(m, (long) p[0] + 3000, 120, 60, 1800, 150, p[1], 35, 1, true);
        p = drive(m, (long) p[0], 90, 60, 1800, 100, p[1], 36, 0, true);
        eq("soot did not fall", rec, m.s.regenOdo);
        is("closed", false, m.s.regenOn);

        m.setSince(240);
        near("typed distance", 240, m.shown("km"), 0);

        // 재생이 끝나고 60초가 되기 전에 시동을 꺼도 끝난 것으로 센다. 앱이 새로 켜져도 같다
        for (int sec : new int[] {10, 30, 55, 65}) {
            for (int again = 0; again < 2; again++) {
                Model a = old(400);
                double[] q = drive(a, 6000, 900, 60, 1800, 150, 50000.2, 35, 1, true);
                int off = (int) q[1];
                q = drive(a, (long) q[0], sec, 60, 1800, 100, q[1], 10, 0, true);
                q = drive(a, (long) q[0], 5, 0, 0, 0, q[1], 10, 0, true);
                if (again == 1) {
                    Properties f = roundTrip(a.save());
                    a = new Model();
                    a.load(f);
                    a.rebooted();
                    q[0] = 20000;
                } else q[0] += 600000;
                q = drive(a, (long) q[0], 600, 60, 1800, 100, q[1], 12, 0, true);
                eq("ended " + sec + " s before switching off, " + again, (int) q[1] - off, a.shown("km"));
            }
        }

        // 재생 중에 시동을 껐다가 곧 다시 걸면 끝난 것이 아니다: 신호가 끊긴 40초, 계기판만 온 180초, 키만 켠 90초
        for (int way = 0; way < 3; way++) {
            Model a = old(400);
            double[] q = drive(a, 6000, 120, 60, 1800, 150, 50000.2, 35, 1, true);
            if (way == 0) q[0] += 40000;
            else if (way == 1) {
                for (int i = 0; i < 720; i++) {
                    q[0] += 250;
                    a.frame(0x8610, avn(0, false), (long) q[0]);
                    a.frame(0x84ED, odoSpeed(0, (int) q[1]), (long) q[0]);
                    a.tick((long) q[0]);
                }
            } else q = drive(a, (long) q[0], 90, 0, 0, 0, q[1], 35, 0, true);
            q = drive(a, (long) q[0], 180, 60, 1800, 100, q[1], 33, 0, true);
            eq("cut off, way " + way, (int) q[1] - 49600, a.shown("km"));
            is("cut off closed " + way, false, a.s.regenOn);
        }

        // 껐다 켜도 재생이 이어지면 한 번의 재생이다
        Model c = old(400);
        double[] q = drive(c, 6000, 120, 60, 1800, 150, 50000.2, 35, 1, true);
        q = drive(c, (long) q[0], 20, 60, 1800, 150, q[1], 33, 0, true);
        q = drive(c, (long) q[0], 300, 60, 1800, 150, q[1], 20, 1, true);
        q = drive(c, (long) q[0], 2, 0, 0, 0, q[1], 20, 0, true);
        q = drive(c, (long) q[0] + 600000, 60, 60, 1800, 100, q[1], 20, 0, true);
        eq("came back on, then cut off", (int) q[1] - 49600, c.shown("km"));
    }

    /** 지난 재생 뒤 km만큼 달린 차. 누적 거리는 50,000 km. */
    static Model old(int km) {
        Model m = new Model();
        drive(m, 5000, 1, 0, 800, 50, 50000.2, 30, 0, true);
        m.setSince(km);
        return m;
    }

    /** 누적 거리를 못 받거나 고칠 때, 그리고 다시 부팅했을 때. */
    static void odometer() {
        Item odo = Items.ALL.get("odo");
        Model m = new Model();
        double[] p = drive(m, 5000, 600, 60, 1800, 100, 1000.5, 23, 0, true);
        m.cfg.get("odo").use(odo, Cfg.OFF);
        p = drive(m, (long) p[0], 1800, 60, 1800, 100, p[1], 23, 0, true);
        near("odometer switched off", 40, m.shown("dist"), .6);
        near("economy without odometer", 13.02, m.shown("eco"), .25);
        m.cfg.get("odo").use(odo, odo.src[0].key);
        p = drive(m, (long) p[0], 600, 60, 1800, 100, p[1], 23, 0, true);
        near("odometer back on", 50, m.shown("dist"), 1.1);

        Model a = new Model();
        p = drive(a, 5000, 600, 60, 1800, 100, 1000.5, 23, 0, true);
        a.setSince(100);
        double was = a.shown("odo");
        a.cfg.get("odo").add = 500;
        a.odoEdited(was);
        eq("since kept", 100, a.shown("km"));
        p = drive(a, (long) p[0], 60, 60, 1800, 100, p[1], 23, 0, true);
        near("corrected odometer is not distance", 11, a.shown("dist"), 1.01);
        eq("corrected odometer", (int) p[1] + 500, a.shown("odo"));
        near("since goes on", 101, a.shown("km"), 1);

        Model b = new Model();
        p = drive(b, 35000, 100, 60, 1800, 100, 1000.5, 23, 0, true);
        Properties f = roundTrip(b.save());
        b = new Model();
        b.load(f);
        b.rebooted();
        drive(b, 160000, 60, 60, 1800, 100, p[1], 23, 0, true);
        near("no trip carried over a reboot", 1, b.shown("dist"), .05);
    }

    static Properties roundTrip(Properties p) {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            p.store(o, null);
            Properties q = new Properties();
            q.load(new ByteArrayInputStream(o.toByteArray()));
            return q;
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    static void settings() {
        Model m = new Model();
        feed(m, OK, 1000);
        Cfg c = m.cfg.get("spd");
        // 속도 식을 0으로 망가뜨려도 달리는 중에는 설정이 열리지 않는다
        c.mul = .001;
        c.add = -100;
        eq("broken primary speed falls back to CAN", 72, m.shown("spd"));
        is("still locked", false, m.parked());
        c.use(Items.ALL.get("spd"), Cfg.OFF);
        is("locked with speed off", false, m.parked());
        // 레버를 늘 0인 자리로 잘못 골라 P로 나와도 마찬가지다
        m.cfg.get("lev").at = 3;
        eq("lever reads P", 0, m.shown("lev"));
        is("locked with a wrong lever", false, m.parked());
        m.cfg.put("lev", Cfg.def(Items.ALL.get("lev")));

        Cfg s = m.cfg.get("soot");
        s.mul = .7;
        s.ok = true;
        m.cfg.get("lev").map = new int[] {0, 7, -1, 5};
        m.cfg.get("boost").use(Items.ALL.get("boost"), "0x492b");
        m.maint[0].last = 80000;
        m.maint[0].at = 24310;
        m.maint[0].every = 8000;
        m.s.price = 1620;
        m.s.cpX = 10;
        Model r = new Model();
        r.load(roundTrip(m.save()));
        eq("mul", .7, r.cfg.get("soot").mul);
        is("ok", true, r.cfg.get("soot").ok);
        eq("lever map", -1, r.cfg.get("lev").map[2]);
        is("source", "0x492b", r.cfg.get("boost").src);
        is("off", Cfg.OFF, r.cfg.get("spd").src);
        eq("maint", 80000, r.maint[0].last);
        eq("every", 8000, r.maint[0].every);
        eq("price", 1620, r.s.price);
        eq("window", 10, r.s.cpX);
        for (Item i : Items.ALL.values()) is("cfg " + i.id, true, m.cfg.get(i.id).same(r.cfg.get(i.id)));

        // 깨진 저장 파일
        Properties p = m.save();
        p.setProperty("c.soot", "0x492|9|99|x");
        p.setProperty("trip", "junk");
        p.setProperty("m.oil", "1|2");
        p.setProperty("price", "-5");
        p.remove("window");
        r.load(p);
        eq("bad cfg", .38824, r.cfg.get("soot").mul);
        eq("bad maint", 10000, r.maint[0].every);
        eq("bad price", 1550, r.s.price);
        eq("no window", 604, r.s.cpX);
        eq("odo kept", 84210, r.s.lastOdo);
        r.load(new Properties());
        eq("empty", -1, r.s.lastOdo);
    }

    /** 2026-12-28 실차: 엔진 신호(0x88xx)는 하나도 없고, 상태는 0.5초마다, 나머지는 바뀔 때만 온다. */
    static void realCar() {
        Model m = new Model();
        long t = 1000;
        m.frame(0x8610, b("05 e4 43 00 00 07 76 07 6d 0b 1f"), t);
        m.frame(0x5D7, b("13 c0 00 00 00 03 40 35"), t);
        eq("range", 316, m.shown("dte"));
        eq("odometer", 213045, m.shown("odo"));
        eq("cluster average 0 is no value", Double.NaN, alt(m, "avg", 0));
        eq("lever not seen yet", Double.NaN, m.shown("lev"));
        is("parked before the first lever message", true, m.parked());
        eq("engine on", 1, m.engine());
        // 정차한 채 10분: 다시 오지 않아도 마지막 값이 지금 값이다
        for (int i = 0; i < 1200; i++) {
            t += 500;
            m.frame(0x8610, b("05 e4 43 00 00 07 6d 07 65 0b 1e"), t);
            m.tick(t);
        }
        eq("range kept", 316, m.shown("dte"));
        eq("odometer kept", 213045, m.shown("odo"));
        is("range not dim", false, m.dim("dte"));
        near("time runs while idling", 10, m.shown("time") / 60000, .02);
        // 출발
        m.frame(0x84D7, b("15 01 03 00 00 00 40 00"), t);
        is("gear D", "D", m.gear());
        is("settings open at a standstill", true, m.parked());
        m.frame(0x84D5, b("31 57 00 00 00 00 08 00"), t);
        eq("outside", 9, m.shown("out"));
        for (int i = 0; i < 240; i++) {
            t += 500;
            m.frame(0x8610, b("05 c4 03 3c 00 07 6d 07 65 0b 1e"), t);
            if (i % 120 == 119) m.frame(0x5D7, new byte[] {0x13, (byte) 0xb0, 0, 0, 0, 3, 0x40, (byte) (0x36 + i / 120)}, t);
            m.tick(t);
        }
        eq("speed", 60, m.shown("spd"));
        is("moving", false, m.parked());
        near("distance", 2, m.shown("dist"), .05);
        m.frame(0x84ED, b("00 20 82 1b 00 00 00 00"), t);
        eq("odometer in 0.1 km", 213045, alt(m, "odo", 1));
        String[] lev = {"16", "17", "10", "18", "14"}, want = {"N", "R", "P", "D", "D"};
        for (int i = 0; i < 5; i++) {
            m.frame(0x84D7, b(lev[i] + " 01 03 00 00 00 20 00"), t);
            is("lever " + lev[i], want[i], m.gear());
        }
        // 엔진을 끄면 시간이 멈추고, 제어기가 조용해지면 1분 뒤 값도 없어진다
        double min = m.shown("time");
        for (int i = 0; i < 20; i++) {
            t += 500;
            m.frame(0x8610, b("05 64 43 00 00 07 6d 07 65 0b 1e"), t);
            m.tick(t);
        }
        eq("engine off", 0, m.engine());
        m.tick(t + 3000);
        eq("engine unknown", -1, m.engine());
        eq("speed gone", Double.NaN, m.shown("spd"));
        eq("range still there", 315, m.shown("dte"));
        m.tick(t + 61000);
        eq("range gone", Double.NaN, m.shown("dte"));
    }

    static final String[] BACK = {"rpm", "num", "cool", "atf", "boost", "lock", "flow", "regen", "iat", "tp0", "tp1", "tp2", "tp3",
        "bv", "ba", "bs", "bt", "bh", "baro"};

    /** v3.0: 이 차에서 온 적 없는 0x88xx CAN은 OBD 뒤로 가고, 실차에서 확인한 내비 메시지는 그대로 앞이다. */
    static void verifiedFirst() {
        Model m = new Model();
        for (String id : BACK) {
            Item i = Items.ALL.get(id);
            is("obd first " + id, true, m.cfg.get(id).src.startsWith("obd:"));
            is("can last " + id, true, Items.absent(i.src[i.src.length - 1].can));
        }
        for (Item i : Items.ALL.values()) if (!i.id.equals("oil")) is("default is not absent " + i.id, false, Items.absent(i.src[0].can));
        is("oil default is CAN only", "0x492", m.cfg.get("oil").src);
        is("spd obd atf first", "obd:2201A0", m.cfg.get("spd").src);
        is("lev nav first", "0x84D7", m.cfg.get("lev").src);
        is("eco app only", 1, Items.ALL.get("eco").src.length);
        is("avg cluster only", 1, Items.ALL.get("avg").src.length);

        // OBD가 앞서고, 없으면 CAN이 대신한다
        m.frame(0x316, b("00 00 E8 1C 00 00 00 00"), 1000);
        eq("rpm falls back to CAN", 1850, m.shown("rpm"));
        m.frame(Obd.RPM, b("1F 40"), 1000);
        eq("rpm uses OBD", 2000, m.shown("rpm"));

        // 속도: 2201A0(TCM) d[6] 우선(1 km/h), 없으면 CAN 0x8610 d[3] 대체
        m.frame(0x8610, avn(72, true), 1000);
        eq("spd falls back to CAN", 72, m.shown("spd"));
        byte[] atf = new byte[40];
        atf[6] = 55;
        m.frame(Obd.ATF, atf, 1000);
        eq("spd uses atf d6", 55, m.shown("spd"));
        m.frame(0x8610, avn(72, true), 70000);
        m.tick(70000);
        eq("spd falls back after atf stale", 72, m.shown("spd"));

        // 계기판 평균이 비어 있어도 앱 계산값이 그 자리에 들어가지 않는다
        m.frame(0x5D7, b("12 70 00 00 00 03 40 3E"), 1000);
        eq("avg stays empty", Double.NaN, m.shown("avg"));

        // 재생: 램프 값과 상관없이 DPF 온도로 판정하고, OBD가 없을 때 램프로 넘어가지 않는다
        for (int lamp = 0; lamp < 4; lamp++) {
            Model r = new Model();
            r.frame(0x492, ems19(0, lamp), 1000);
            eq("lamp alone is not regen " + lamp, Double.NaN, r.shown("regen"));
            byte[] d = new byte[40];
            d[32] = 107;   // 602°C
            r.frame(Obd.DPF, d, 1000);
            eq("hot is regen " + lamp, 1, r.shown("regen"));
            d = new byte[40];
            d[32] = 21;    // 198°C
            r.frame(Obd.DPF, d, 1100);
            eq("cool is not regen " + lamp, 0, r.shown("regen"));
        }

        // 고른 출처의 값이 범위를 벗어나면 다음 출처를 쓰고, 다음도 없으면 값 없음이다
        Model o = new Model();
        o.cfg.get("rpm").use(Items.ALL.get("rpm"), "0x316");
        o.frame(0x316, b("00 00 FE FF 00 00 00 00"), 1000);
        eq("odd alone", Double.NaN, o.shown("rpm"));
        o.frame(Obd.RPM, b("1F 40"), 1000);
        eq("odd falls back", 2000, o.shown("rpm"));
        o.cfg.get("rpm").mul = .3;
        eq("edited formula is shown as it is", Double.NaN, o.shown("rpm"));
        o.frame(0x492, new byte[8], 1000);
        eq("empty 0x492 is not -40 oil", Double.NaN, o.shown("oil"));

        // 두 소모량 신호가 같이 와도 화면에 쓰는 OBD만 쌓는다
        Model f = new Model();
        long t = 1000;
        for (int i = 0; i < 3600; i++) {
            t += 1000;
            f.frame(0x8610, avn(60, true), t);
            f.frame(Obd.FLOW, b("00 78"), t);          // 6 L/h
            f.frame(0x200, le(i % 2 == 0 ? 1000 : 0xffff), t + 500);
            f.tick(t + 500);
        }
        near("only the shown flow is added", 6, f.shown("used"), .01);

        // v2.9(format 5) 저장 파일: 손대지 않은 CAN 기본은 OBD로, 확인했거나 고친 것은 그대로
        Model s = new Model();
        for (String id : BACK) {
            Item i = Items.ALL.get(id);
            s.cfg.get(id).use(i, i.src[i.src.length - 1].key);
        }
        s.cfg.get("cool").ok = true;
        s.cfg.get("atf").add = -41;
        Properties p = roundTrip(s.save());
        p.setProperty("format", "5");
        p.setProperty("c.eco", "0x5D7|0|0|0.1|0.0|1|0,7,6,5|0");
        p.remove("c.avg");
        p.remove("gap");
        Model n = new Model();
        n.load(p);
        for (String id : BACK) {
            boolean kept = id.equals("cool") || id.equals("atf");
            is("format 5 " + id, !kept, n.cfg.get(id).src.startsWith("obd:"));
        }
        is("format 5 eco", "app", n.cfg.get("eco").src);
        is("format 5 avg", "0x5D7", n.cfg.get("avg").src);
        eq("no gap saved", 0, n.s.gapKm);

        // format 6에서 직접 고른 출처는 다시 읽어도 그대로다
        lamp(n);
        Model k = new Model();
        k.load(roundTrip(n.save()));
        is("chosen source kept", "0x492", k.cfg.get("regen").src);
    }

    /** 60 km/h, 6 L/h(참값 10 km/L). flow가 false면 소모량이 오지 않는다. */
    static long cruise(Model m, long t, int seconds, boolean flow, double[] km) {
        for (int i = 0; i < seconds * 2; i++) {
            t += 500;
            km[0] += 60 / 7200.0;
            m.frame(0x8610, avn(60, true), t);
            if (i % 2 == 0) m.frame(0x5D7, new byte[] {0x12, 0x70, 0, 0, 0, 3, (byte) (0x40 + ((int) km[0] >> 8)), (byte) (int) km[0]}, t);
            if (flow) m.frame(Obd.FLOW, b("00 78"), t + 100);
            m.tick(t + 200);
        }
        return t;
    }

    /** 소모량이 끊긴 구간의 거리는 시동 후 연비에서 빠진다(v3.0). */
    static void gaps() {
        Model m = new Model();
        double[] km = {0};
        long t = cruise(m, 10000, 600, true, km);
        near("eco without gap", 10, m.shown("eco"), .05);
        t = cruise(m, t, 300, false, km);
        eq("eco hidden in the gap", Double.NaN, m.shown("eco"));
        t = cruise(m, t, 5, true, km);
        near("eco after the gap", 10, m.shown("eco"), .1);
        near("distance keeps the gap", 15.08, m.shown("dist"), .1);
        near("fuel distance", 10.08, m.fuelKm(), .1);

        // 끊긴 사이에 앱이 다시 켜져도 이어진다
        t = cruise(m, t, 300, false, km);
        Model r = new Model();
        r.load(roundTrip(m.save()));
        t = cruise(r, t, 60, true, km);
        near("eco after restart in a gap", 10, r.shown("eco"), .1);

        // 어댑터가 5분 늦게 연결된 주행
        Model l = new Model();
        km[0] = 0;
        t = cruise(l, 10000, 300, false, km);
        t = cruise(l, t, 300, true, km);
        near("late adapter", 10, l.shown("eco"), .1);

        // 짧게 여러 번 끊겨도 쌓이지 않는다
        for (int i = 0; i < 20; i++) {
            t = cruise(l, t, 10, false, km);
            t = cruise(l, t, 30, true, km);
        }
        near("many short gaps", 10, l.shown("eco"), .15);

        // 새 주행은 0부터
        t = cruise(l, t + 120000, 120, true, km);
        near("new trip has no gap", 0, l.s.gapKm, .02);
        near("new trip eco", 10, l.shown("eco"), .15);
    }

    /** ATMA가 스스로 끝날 때: 쉬는 시간, 필터 좁히기, 그만두기(v3.0). */
    static void retry() {
        SniffRetry r = new SniffRetry();
        is("retry ready", true, r.ready(0));
        int[] want = {SniffRetry.AGAIN, SniffRetry.AGAIN, SniffRetry.NARROW, SniffRetry.AGAIN, SniffRetry.AGAIN, SniffRetry.STOP};
        long t = 1000;
        int starts = 0;
        for (int w : want) {
            while (!r.ready(t)) t += 10;
            r.started(t, r.narrow() ? "7E8" : "7EX");
            starts++;
            t += 500;
            is("drop " + starts, w, r.drop(t));
            if (w == SniffRetry.AGAIN) is("waits " + starts, false, r.ready(t + 900));
        }
        is("starts at most", 6, starts);
        is("over within", true, t < 15000);

        // 30초 넘게 들은 세션도 연결당 시작 횟수 상한(MAX*2)은 넘지 않는다
        r.reset();
        is("reset widens", false, r.narrow());
        int longRuns = 0;
        for (int i = 0; i < 20; i++) {
            while (!r.ready(t)) t += 10;
            r.started(t, "7EX");
            t += 30000;
            longRuns++;
            int act = r.drop(t);
            is("long run " + i, i < SniffRetry.MAX * 2 - 1 ? SniffRetry.AGAIN : SniffRetry.STOP, act);
            if (act == SniffRetry.STOP) break;
        }
        is("long runs capped", SniffRetry.MAX * 2, longRuns);
        // 31초마다 스스로 끊기는 어댑터도 6번 시작하고 멈춘다
        r.reset();
        t = 1000;
        int periodic = 0;
        for (int i = 0; i < 50; i++) {
            while (!r.ready(t)) t += 10;
            r.started(t, "7EX");
            t += 31000;
            int act = r.drop(t);
            periodic++;
            if (act == SniffRetry.STOP) break;
        }
        is("periodic drops capped", SniffRetry.MAX * 2, periodic);
        // v3.4.9: STOP은 영구 중단이 아니라 60초 무송신 대기 뒤 다시 시도한다
        is("stop waits", false, r.ready(t + SniffRetry.STOP_WAIT_MS - 1));
        is("stop retries later", true, r.ready(t + SniffRetry.STOP_WAIT_MS));
        // STOP 뒤 reset()하면 바로 다시 시작한다
        r.reset();
        is("reset after stop widens", false, r.narrow());
        is("reset after stop ready", true, r.ready(0));
        // 짧은 엿듣기를 우리가 끝내는 것으로는 실패가 지워지지 않는다
        r.reset();
        for (int i = 0; i < 2; i++) {
            r.started(t, "7EX");
            r.drop(t + 100);
            r.started(t + 5000, "7EX");
            r.stopped(t + 15000);
            t += 20000;
        }
        r.started(t, "7EX");
        is("short stops do not clear", SniffRetry.NARROW, r.drop(t + 100));
        // 어댑터가 7EX를 몰라 7E8로 시작했으면 3번째에 그만둔다
        r.reset();
        for (int i = 0; i < 3; i++) {
            r.started(t, "7E8");
            is("already narrow " + i, i < 2 ? SniffRetry.AGAIN : SniffRetry.STOP, r.drop(t + 100));
        }
    }

    /** v3.1 감사 수정: 폴링 기아·NRC·스니핑 경계·시간역행·센티널·연료 점프 회귀 시험. */
    static void audit() {
        // 1) 마지막 fast(0104)가 백오프여도 COOL 같은 slow가 한 바퀴마다 선택된다
        Set<Integer> w = new LinkedHashSet<Integer>(java.util.Arrays.asList(
            Obd.RPM, Obd.MAP, Obd.MAF, Obd.FLOW, Obd.DPF, Obd.LOAD, Obd.COOL));
        Poll p = new Poll();
        long now = 0;
        int loadFails = 0, coolAfter = 0, coolAt = 0, nextCool = -1;
        for (int k = 0; k < 2000; k++) {
            Obd.Req r = p.next(w, now);
            if (r == null) { now += 10; continue; }
            if (r.key == Obd.LOAD) {
                if (loadFails < 2) loadFails++;
                p.done(r, Elm.NONE, now);
            } else {
                if (r.key == Obd.COOL) { coolAfter++; coolAt = k; if (k > nextCool) nextCool = k + 30; }
                p.done(r, Elm.OK, now);
            }
            now += 100;
        }
        is("poll slow not starved", true, coolAfter >= 20);   // 200초 동안 대략 30~40회
        // 2) 거절은 연속 두 번일 때만 never
        Poll pr = new Poll();
        Set<Integer> co = new HashSet<Integer>(java.util.Arrays.asList(Obd.COOL));
        Obd.Req q = pr.next(co, 0); pr.done(q, Elm.REFUSED, 0);
        q = pr.next(co, 3000); pr.done(q, Elm.BUS, 3000);
        q = pr.next(co, 6000); pr.done(q, Elm.REFUSED, 6000);
        is("refused not consecutive", false, pr.never(Obd.COOL));
        q = pr.next(co, 9000); pr.done(q, Elm.REFUSED, 9000);
        is("refused consecutive", true, pr.never(Obd.COOL));

        // 3) Elm NRC: 0x21/0x22/0x78은 일시, 0x31만 REFUSED; OK가 뒤에 오면 code 초기화
        for (String h : new String[] {"7E8037F0121\r", "7E8037F0122\r", "7E8037F0178\r"}) {
            Elm.Reply r = Elm.parse(h, Obd.get(Obd.RPM));
            is("nrc transient " + h.trim(), Elm.NONE, r.state);
        }
        is("nrc 31 refused", Elm.REFUSED, Elm.parse("7E8037F0131\r", Obd.get(Obd.RPM)).state);
        Elm.Reply rr = Elm.parse("7E8037F0131\r7E803410C1F40\r", Obd.get(Obd.RPM));
        is("ok clears code state", Elm.OK, rr.state);
        eq("ok clears code", 0, rr.code);
        Elm.Reply shortR = Elm.parse("7E803410C\r", Obd.get(Obd.RPM));
        is("short 41 is bad", Elm.BAD, shortR.state);
        is("short 41 not foreign", false, shortR.foreign);

        // 4) Sniffer: 비-OBD 헤더, 빈 41, 단일 프레임 뒤 stale 이어짐, 9바이트 거부
        Sniffer s = new Sniffer();
        is("sniff non-obd single ignored", null, s.feed("545 06 41 0C 1F 40 00 00", 1000));
        is("sniff non-obd activity false", false, s.activity());
        s = new Sniffer();
        s.feed("545 10 0A 41 0C 1F 40 00 00", 1000);
        is("sniff non-obd ff ignored", null, s.feed("545 21 40 00 00 00 00 00 00", 1100));
        s = new Sniffer();
        is("sniff empty 41 ignored", null, s.feed("7E8 02 41 0C", 1000));
        s.feed("7E8 10 0A 41 0C 1F 40 00 00", 1000);
        Sniffer.Msg sm = s.feed("7E8 03 41 0C 1F 40", 1100);
        is("sniff single after ff ok", 0x1000C, sm == null ? null : Integer.valueOf(sm.key));
        is("sniff stale continuation cleared", null, s.feed("7E8 21 40 00 00 00 00 00 00", 1200));
        is("sniff 9 byte rejected", null, new Sniffer().feed("7E8 09 41 0C 1F 40 00 00 00 00 00", 1000));
        is("sniff 7 byte single accepted", 0x1000C, new Sniffer().feed("7E8 07 41 0C 1F 40 00 00 00", 1000) == null ? null : Integer.valueOf(0x1000C));

        // 5) SniffGate(v3.4.3): foreign/엿보기 활동은 엿듣기 고정, 재시도 없음, reset만 능동 복귀
        SniffGate g = new SniffGate();
        is("gate starts active", SniffGate.ACTIVE, g.state());
        g.foreign(1000);
        is("gate foreign locks sniff", true, g.sniffing());
        is("gate foreign sniffAt", 1000L, g.sniffAt());
        g.foreign(2000);
        is("gate foreign after sniff ignored", 1000L, g.sniffAt());
        is("gate locked never checkDue", false, g.checkDue(999999));
        g.silence();
        is("gate silent", true, g.silent());
        is("gate silent not sniff", false, g.sniffing());
        g.reset();
        is("gate reset active", SniffGate.ACTIVE, g.state());

        // 6) RpmTone 시간 역행 600초에도 avg가 NaN이 되지 않는다(NaN이면 다음 상승을 NONE으로 놓친다)
        RpmTone rt = new RpmTone();
        rt.update(1000, 0); rt.update(1000, 1000000);
        eq("tone rollback returns none", RpmTone.NONE, rt.update(1000, 0));
        eq("tone rollback still tracks up", RpmTone.UP, rt.update(1500, 250));
        // 7) UiFx NaN
        eq("fx mix nan", 0xff112233, UiFx.mix(0xff112233, 0xffffffff, Double.NaN));
        eq("fx rate nan full", 0, UiFx.rate(1, Double.NaN));
        eq("fx boost 1.22 hot", 0.6, UiFx.boostHeat(1.22));

        // 8) 0xFF 센티널: oil(0x492 d4) / iat / dt / regen
        Model m = new Model();
        m.frame(0x492, b("00 00 80 3E FF 00 00 00"), 1000);
        eq("oil 0xff none", Double.NaN, m.shown("oil"));
        byte[] dpf = new byte[40];
        dpf[20] = (byte) 255; dpf[31] = 20; dpf[32] = (byte) 255;
        m.frame(Obd.DPF, dpf, 1000);
        eq("iat 0xff none", Double.NaN, m.shown("iat"));
        eq("dt 0xff none", Double.NaN, m.shown("dt"));
        eq("regen dt 0xff none", Double.NaN, m.shown("regen"));
        dpf[20] = (byte) 254; dpf[32] = 0;
        m.frame(Obd.DPF, dpf, 1100);
        near("iat raw 254", 254 * .784314 - 50, m.shown("iat"), 1e-3);

        // 9) 연료: 20 L 점프(40단위)는 바로, 8 L 이하 점프는 기존처럼 거른다
        Model f = new Model();
        byte[] fu = new byte[5];
        fu[4] = 72;
        f.frame(Obd.FUEL, fu, 1000);
        byte[] jump = new byte[5]; jump[4] = 112;
        f.frame(Obd.FUEL, jump, 61000);
        eq("fuel big jump fresh", 56, f.shown("left"));
        byte[] small = new byte[5]; small[4] = 100;
        f.frame(Obd.FUEL, small, 121000);
        near("fuel small step filtered", 55.5, f.shown("left"), 1e-6);

        // 10) 재생: 60초 stale 동안 regenMs가 늘지 않고, 신호가 0으로 돌아오면 완료(주행거리)로 남기지 않는다
        Model rm = new Model();
        lamp(rm);
        double[] km = {50000.2};
        long tt = 1000;
        long[] q1 = driveAt(rm, tt, 120, 60, 1800, 150, km[0], 35, 1);
        tt = q1[0]; km[0] = q1[1] / 1000.0;
        is("audit regen on", true, rm.s.regenOn);
        double ms0 = rm.s.regenMs;
        for (int i = 0; i < 12; i++) {   // 3초: 2.5초 신선도 창이 지난 뒤부터는 더하지 않는다
            tt += 250;
            rm.frame(0x8610, avn(60, true), tt);
            rm.frame(0x84ED, odoSpeed(60, (int) km[0]), tt);
            rm.tick(tt);
        }
        double ms1 = rm.s.regenMs;
        is("regen stale only within fresh window", true, ms1 - ms0 <= Model.FAST_MS);
        for (int i = 0; i < 120; i++) {   // 추가 30초: 더 늘지 않는다
            tt += 250;
            rm.frame(0x8610, avn(60, true), tt);
            rm.frame(0x84ED, odoSpeed(60, (int) km[0]), tt);
            rm.tick(tt);
        }
        near("regen stale ms frozen", ms1, rm.s.regenMs, 1e-6);
        long[] q2 = driveAt(rm, tt + 1000, 10, 60, 1800, 100, km[0], 35, 0);
        is("regen closed after stale then off", false, rm.s.regenOn);

        // 11) 엔진 정지 중에는 재생을 시작하지 않는다
        Model rm2 = new Model();
        lamp(rm2);
        rm2.frame(0x8610, avn(0, false), 1000);
        for (int i = 0; i < 20; i++) {
            rm2.frame(0x492, ems19(35, 1), 1000 + i * 250);
            rm2.tick(1000 + i * 250);
        }
        is("regen not started while engine off", false, rm2.s.regenOn);

        // 11b) 엔진이 1분 넘게 꺼져 있었다가 켜지면 연료 표본을 새 기준으로 받는다
        Model fe = new Model();
        byte[] f1 = new byte[5]; f1[4] = 72;
        fe.frame(Obd.FUEL, f1, 1000);
        for (long t = 1250; t <= 65000; t += 250) {
            fe.frame(0x8610, avn(0, false), t);
            fe.tick(t);
        }
        byte[] f2 = new byte[5]; f2[4] = 100;
        fe.frame(Obd.FUEL, f2, 66000);
        eq("fuel after engine off fresh", 50, fe.shown("left"));

        // 12) State 깨진 값: 음수/Infinity 거부, 창 좌표 화면 범위 클램프
        State st = new State();
        Properties sp = new Properties();
        st.save(sp);
        sp.setProperty("trip", "true|false|5000|-100|60000|1.0|1.0|1.0|0.0|100|false");
        st = State.load(sp);
        eq("state negative trip ignored", 0, st.offMs);
        State st2 = new State();
        Properties p2 = new Properties();
        st2.save(p2);
        p2.setProperty("life", "1|1|Infinity|0|0");
        st2 = State.load(p2);
        is("state infinite leftBase rejected", true, Double.isNaN(st2.leftBase));
        Properties p3 = new Properties();
        new State().save(p3);
        p3.setProperty("window", "800|800|800|800");
        st2 = State.load(p3);
        eq("state window x clamps", 799, st2.naviX);
        eq("state window y clamps", 479, st2.naviY);

        // 13) Model.load은 순간 프레임·캐시를 비운다
        Model lm = new Model();
        lm.frame(Obd.RPM, b("1F 40"), 1000);
        lm.tick(1000);
        lm.load(roundTrip(lm.save()));
        is("load clears frames", null, lm.frame(Obd.RPM));
        eq("load resets now", 0, lm.now);
    }

    /** drive()와 같되 시간(ms)과 거리(km)를 돌려준다. */
    static long[] driveAt(Model m, long t, int seconds, int kmh, int rpm, int flow, double km, int soot, int regen) {
        lamp(m);
        for (int i = 0; i < seconds * 10; i++) {
            t += 100;
            km += kmh / 36000.0;
            m.frame(0x316, rpm(rpm), t);
            m.frame(0x200, le(flow), t);
            m.frame(0x84ED, odoSpeed(kmh, (int) km), t);
            m.frame(0x8610, avn(kmh, rpm > 0), t);
            if (i % 2 == 0) {
                m.frame(0x492, ems19(soot, regen), t);
                m.frame(Obd.SOOT, obdSoot(soot), t);
                m.frame(0x5D7, odo5d7((int) km), t);
            }
            if (i % 2 == 1) m.tick(t);
        }
        return new long[] {t, (long) (km * 1000)};
    }

    /** 1.2에서 저장한 설정은 손대지 않은 것만 새 출처로 바뀐다. */
    static void upgrade() {
        Item lev = Items.ALL.get("lev");
        for (int way = 0; way < 4; way++) {
            Model m = new Model();
            m.cfg.get("lev").use(lev, "0x111");
            if (way == 1) m.cfg.get("lev").ok = true;
            if (way == 2) m.cfg.get("lev").map[0] = 1;
            Properties p = roundTrip(m.save());
            if (way < 3) p.setProperty("format", "1");
            p.setProperty("c.spd", "0x84ED|0|0|1.0|0.0|1|0,7,6,5|0");
            p.remove("c.out");
            Model r = new Model();
            r.load(p);
            is("speed source " + way, "obd:2201A0", r.cfg.get("spd").src);
            is("lever source " + way, way > 0 ? "0x111" : "0x84D7", r.cfg.get("lev").src);
            is("new item " + way, "0x84D5", r.cfg.get("out").src);
        }
    }

    /** OBD 답(서비스·번호를 뺀 데이터)을 넣었을 때의 값과, OBD가 없을 때 CAN으로 넘어가는지. */
    static void obd() {
        Model m = new Model();
        long t = 1000;
        m.frame(Obd.RPM, b("09 FC"), t);
        eq("obd rpm", 639, m.shown("rpm"));
        m.frame(Obd.COOL, b("7B"), t);
        eq("obd coolant", 83, m.shown("cool"));
        m.frame(Obd.FLOW, b("00 64"), t);
        near("obd flow", 5.0, m.shown("flow"), 1e-9);
        byte[] baro = new byte[10];
        baro[9] = 74;
        m.frame(Obd.BARO, baro, t);
        near("obd baro", 74 * 13.72549, m.shown("baro"), 1e-4);
        byte[] map = new byte[1];
        map[0] = 101;
        m.frame(Obd.MAP, map, t);
        near("obd boost", (101 * 10 - 74 * 13.72549) / 1000, m.shown("boost"), 1e-4);

        byte[] atf = new byte[24];
        atf[13] = (byte) (90 + 40);
        atf[20] = 8;
        atf[21] = 3;
        atf[22] = 0x10;
        m.frame(Obd.ATF, atf, t);
        eq("obd atf", 90, m.shown("atf"));
        eq("obd gear", 3, m.shown("num"));
        eq("obd lock", 1, m.shown("lock"));
        Item levI = Items.ALL.get("lev");
        Cfg lev = Cfg.fromSrc(levI, levI.find("obd:2201A0"));
        eq("obd lever D", 3, m.shown(levI, lev));
        atf[20] = 11;
        m.frame(Obd.ATF, atf, t);
        eq("obd lever P", 0, m.shown(levI, lev));
        atf[20] = 10;
        m.frame(Obd.ATF, atf, t);
        eq("obd lever R", 1, m.shown(levI, lev));
        atf[20] = 9;
        m.frame(Obd.ATF, atf, t);
        eq("obd lever N", 2, m.shown(levI, lev));
        atf[20] = 12;
        m.frame(Obd.ATF, atf, t);
        eq("obd lever sport D", 3, m.shown(levI, lev));

        byte[] dpf = new byte[40];
        dpf[20] = 78;
        dpf[31] = 50;
        dpf[32] = 100;
        m.frame(Obd.DPF, dpf, t);
        near("obd dp", 50 * 4.31373 - 100, m.shown("dp"), 1e-4);
        near("obd dt", 100 * 4.70588 + 99, m.shown("dt"), 1e-4);
        near("obd iat", 78 * .784314 - 50, m.shown("iat"), 1e-4);
        eq("obd regen on", 1, m.shown("regen"));
        dpf[32] = 80;
        m.frame(Obd.DPF, dpf, t + 1000);
        eq("obd regen off", 0, m.shown("regen"));

        byte[] soot = new byte[8];
        soot[7] = 37;
        m.frame(Obd.SOOT, soot, t);
        near("obd soot", 37 * .38824, m.shown("soot"), 1e-4);

        byte[] since = new byte[54];
        since[36] = 10;
        since[46] = 1;
        since[47] = 2;
        m.frame(Obd.SINCE, since, t);
        near("obd km", (256 + 2) * .256, m.shown("km"), 1e-6);
        Item dpI = Items.ALL.get("dp");
        near("obd dp ED03", 10 * 4.31373, m.shown(dpI, Cfg.fromSrc(dpI, dpI.find("obd:22ED03"))), 1e-4);

        byte[] bat = new byte[42];
        bat[32] = 0x00; bat[33] = 0x65;   // 101 -> 10.1 A
        bat[34] = 0x21; bat[35] = 0x34;   // 8500 -> 14.5 V
        bat[36] = 0x00; bat[37] = 0x5E;   // 94 -> 7.0 °C
        bat[9] = 86;
        bat[10] = 92;
        bat[20] = 70;
        m.frame(Obd.BAT, bat, t);
        near("obd bv", 14.5, m.shown("bv"), 0.001);
        near("obd ba", 10.1, m.shown("ba"), 0.001);
        near("obd bt", 7.0, m.shown("bt"), 0.001);
        eq("obd bs", 86, m.shown("bs"));
        eq("obd bh", 92, m.shown("bh"));
        eq("obd bc", 70, m.shown("bc"));

        // OBDb Kia-Stinger 2018 실차 캡처: 바퀴 순서는 앞왼쪽·앞오른쪽·뒤오른쪽·뒤왼쪽(4바이트씩)
        byte[] tp = b("FF FF FF 80 A6 53 04 00 A5 52 04 00 C0 54 04 00 C1 54 04 00 FB 87 AF 87 AF 92 BE 92 BE");
        m.frame(Obd.TPMS_REQ, tp, t);
        near("obd tp0", 33.2, m.shown("tp0"), 1e-6);
        eq("obd tt0", 33, m.shown("tt0"));
        near("obd tp1", 33.0, m.shown("tp1"), 1e-6);
        eq("obd tt1", 32, m.shown("tt1"));
        near("obd tp2 RL", 38.6, m.shown("tp2"), 1e-6);
        eq("obd tt2 RL", 34, m.shown("tt2"));
        near("obd tp3 RR", 38.4, m.shown("tp3"), 1e-6);
        eq("obd tt3 RR", 34, m.shown("tt3"));

        byte[] fuel = new byte[5];
        fuel[4] = 72;
        m.frame(Obd.FUEL, fuel, t);
        eq("obd fuel left", 36, m.shown("left"));

        // v2.8 엔진 OBD 표준 PID: 응답에서 41 PID를 뺀 데이터 기준
        m.frame(Obd.LOAD, b("80"), t);
        near("obd load", 128 * 100.0 / 255, m.shown("load"), 1e-9);
        m.frame(Obd.THR, b("40"), t);
        near("obd throttle", 64 * 100.0 / 255, m.shown("thr"), 1e-9);
        m.frame(Obd.PEDAL, b("80"), t);
        near("obd pedal", 128 * 100.0 / 255, m.shown("pedal"), 1e-9);
        m.frame(Obd.RAIL, b("0B B8"), t);       // 3000 × 10 kPa = 300 bar
        near("obd rail", 300.0, m.shown("rail"), 1e-9);
        m.frame(Obd.INJ, b("69 00"), t);        // 26880 / 128 − 210 = 0°
        near("obd inj zero", 0, m.shown("inj"), 1e-9);
        m.frame(Obd.INJ, b("6A 00"), t);        // +2°
        near("obd inj +2", 2, m.shown("inj"), 1e-9);
        m.frame(Obd.TQ, b("7D"), t);
        eq("obd torque 0", 0, m.shown("tq"));
        m.frame(Obd.TQ, b("8C"), t);            // 140 − 125 = 15 %
        eq("obd torque 15", 15, m.shown("tq"));
        m.frame(Obd.CAT, b("0B B8"), t);        // 300 − 40 = 260 °C
        near("obd cat", 260, m.shown("cat"), 1e-9);
        // 0178: b0=지원 비트맵, b1..b2=센서1 3000 → 300 − 40 = 260 °C
        m.frame(Obd.EGT, b("0F 0B B8 00 00 00 00 00 00"), t);
        near("obd egt sensor1", 260, m.shown("egt"), 1e-9);
        // 응답이 짧으면 0178은 값 없음(22ED03 대체가 없으면 NaN)
        Model shortEgt = new Model();
        shortEgt.frame(Obd.EGT, b("0F 0B"), t + 1);
        eq("obd egt short none", Double.NaN, shortEgt.shown("egt"));

        // EGR은 0169가 1바이트(00)만 주고 012C/012D 값도 신뢰할 수 없어 v1.6에서 뺐다.

        // 엔진 응답이 끊기면 빠른 값은 2.5초 뒤 사라진다
        m.tick(t + 1000);
        m.tick(t + 4001);
        eq("obd rpm stale", Double.NaN, m.shown("rpm"));
    }

    static void elm() throws Exception {
        Elm.Reply r = Elm.parse("7E804410C09FC\r", Obd.get(Obd.RPM));
        is("elm state", Elm.OK, r.state);
        is("elm rpm bytes", "09 FC", hex(r.d));
        String dpf = "7E8104E62E0F1EFFF3B\r7E82100000BC7D40000\r7E822A64ABFA598571A\r7E8235C875D8171560D\r7E8243000102E340000\r7E82500000000000000\r7E826BE9FFF5F002E8B\r7E827888A7F00268D85\r7E828867F4800000088\r7E82988020002003E4D\r7E82AE0053BB14CB14C\r7E82B0041AAAAAAAAAA\r";
        r = Elm.parse(dpf, Obd.get(Obd.DPF));
        is("elm dpf state", Elm.OK, r.state);
        eq("elm dpf len", 75, r.d.length);
        eq("elm dpf AF", 0, r.d[31] & 255);
        eq("elm dpf AG", 0, r.d[32] & 255);
        eq("elm dpf U", 129, r.d[20] & 255);
        // v2.8: 0178(배기가스 온도, 11바이트=멀티프레임) 파싱
        r = Elm.parse("7E8100B41780F0BB800\r7E8210000000000\r", Obd.get(Obd.EGT));
        is("elm egt state", Elm.OK, r.state);
        eq("elm egt len", 9, r.d.length);
        eq("elm egt bitmap", 0x0F, r.d[0] & 255);
        eq("elm egt b1", 0x0B, r.d[1] & 255);
        r = Elm.parse("7E8037F2231\r", Obd.get(Obd.DPF));
        is("elm refused", Elm.REFUSED, r.state);
        eq("elm refused code", 0x31, r.code);

        Set<Integer> fast = new HashSet<Integer>();
        fast.add(Obd.RPM);
        Set<Integer> all = new HashSet<Integer>();
        all.add(Obd.RPM);
        all.add(Obd.COOL);
        Poll p = new Poll();
        Obd.Req q = p.next(fast, 0);
        is("poll fast first", Obd.RPM, q.key);
        p.done(q, Elm.OK, 0);
        is("poll fast waits 250ms", null, p.next(fast, 100));
        q = p.next(fast, 500);
        is("poll fast again", Obd.RPM, q.key);
        p.done(q, Elm.OK, 500);
        Obd.Req slow = p.next(all, 500);
        is("poll slow next", Obd.COOL, slow.key);
        p.done(slow, Elm.REFUSED, 500);
        is("not never after one refused", false, p.never(Obd.COOL));
        Set<Integer> cool = new HashSet<Integer>();
        cool.add(Obd.COOL);
        is("refused retried once", Obd.COOL, p.next(cool, 3000).key);
        p.done(slow, Elm.REFUSED, 3000);
        is("never after two refused", true, p.never(Obd.COOL));
        is("refused not asked again", null, p.next(cool, 100000));
        is("one refused", 1, p.refused());

        // 다른 진단기 응답이 섞인 원문에서 이 요청의 응답만 뽑는다 (double-obd).
        String foreign = "7E8100A62ED29112233\r7E82144556677\r";
        r = Elm.parse(foreign + "7E803410567\r", Obd.get(Obd.COOL));
        is("mixed foreign first state", Elm.OK, r.state);
        is("mixed foreign first bytes", "67", hex(r.d));
        r = Elm.parse(foreign + dpf, Obd.get(Obd.DPF));
        is("mixed foreign multi state", Elm.OK, r.state);
        eq("mixed foreign multi len", 75, r.d.length);
        eq("mixed foreign multi AF", 0, r.d[31] & 255);
        r = Elm.parse("7E82144556677\r" + dpf, Obd.get(Obd.DPF));
        is("orphan tail ignored state", Elm.OK, r.state);
        eq("orphan tail ignored len", 75, r.d.length);

        // 우리 응답 뒤에 남의 응답이 붙은 실제 로그(19:46:06): 우리 값은 그대로 두고 foreign만 표시한다
        r = Elm.parse("7E80341056A\r7E8102562ED01FFFF7E\r7E821F8001D4C288649\r7E8224B93A009251300\r"
            + "7E8230F0FB100FF1A00\r7E824024AC75FFF1E03\r7E82500001D55555555\r", Obd.get(Obd.COOL));
        is("foreign mixed state", Elm.OK, r.state);
        is("foreign mixed bytes", "6A", hex(r.d));
        is("foreign mixed flag", true, r.foreign);
        // 21:07:35 로그: 우리 0133 응답 뒤 남의 0104와 22ED05
        r = Elm.parse("7E803413365\r7E803410465\r7E8102462ED05BCF3FF\r7E821F800FF00000000\r7E82200000000000000\r"
            + "7E823001F151F15FF00\r7E82400007F0616020E\r7E82519015555555555\r", Obd.get(Obd.BARO_STD));
        is("foreign 0133 state", Elm.OK, r.state);
        is("foreign 0133 bytes", "65", hex(r.d));
        is("foreign 0133 flag", true, r.foreign);
        // 깨끗한 응답
        r = Elm.parse("7E804410C0C5E\r", Obd.get(Obd.RPM));
        is("foreign clean flag", false, r.foreign);
        // 남의 첫 프레임이 먼저 와도 우리 응답을 찾고 foreign을 남긴다
        r = Elm.parse("7E8100A62ED29112233\r7E82144556677\r7E803410567\r", Obd.get(Obd.COOL));
        is("foreign before state", Elm.OK, r.state);
        is("foreign before flag", true, r.foreign);
        // 첫 프레임 없이 남은 이어짐 프레임(2201A0 NONE 같은 경우)
        r = Elm.parse("7E923089F0F0A0E01FF\r7E924C1C00D00C63800\r", Obd.get(Obd.ATF));
        is("foreign orphan state", Elm.NONE, r.state);
        is("foreign orphan flag", true, r.foreign);
        // 7F는 요청 번호가 없어 우리 것으로 본다. 다른 서비스의 7F는 남의 것
        r = Elm.parse("7E8037F2231\r", Obd.get(Obd.DPF));
        is("foreign refused ours", false, r.foreign);
        r = Elm.parse("7E8037F0131\r", Obd.get(Obd.DPF));
        is("foreign refused other sid state", Elm.NONE, r.state);
        is("foreign refused other sid flag", true, r.foreign);
        // 통신 오류는 foreign이 아니다
        r = Elm.parse("CAN ERROR", Obd.get(Obd.RPM));
        is("foreign bus state", Elm.BUS, r.state);
        is("foreign bus flag", false, r.foreign);

        // ATMA 엿듣기: 흐름 제어/필터를 풀고 ATMA를 보낸 뒤 줄을 읽고, '\r'로 멈춰 '>'를 받는다
        FakeElm fp = new FakeElm("7E804410C0C5E", "7E8102562ED01FFFF7E", "7E821F8001A37298E49");
        Elm em = new Elm(fp, new Elm.Log() {
            @Override public void line(String s) {}
        });
        String filter = em.monitorStart(false);
        is("monitor start cfc0", true, fp.log.indexOf("ATCFC0\r") >= 0);
        is("monitor filter ALL", "ALL", filter);
        is("monitor start filter mask zero", true, fp.log.indexOf("ATCM000\r") >= 0);
        is("monitor start atma", true, fp.log.indexOf("ATMA\r") >= 0);
        is("monitor active", true, em.monitoring());
        is("monitor line1", "7E804410C0C5E", em.monitorLine(0));
        is("monitor line2", "7E8102562ED01FFFF7E", em.monitorLine(0));
        is("monitor line3", "7E821F8001A37298E49", em.monitorLine(0));
        is("monitor line end", null, em.monitorLine(0));
        em.monitorStop();
        is("monitor stop active false", false, em.monitoring());
        is("monitor stop sent ATI", true, fp.log.toString().endsWith("ATI\r"));
        // 다음 능동 요청은 흐름 제어를 되살리고 헤더/필터를 다시 세운 뒤 정상 응답을 받는다
        r = em.ask(Obd.get(Obd.RPM));
        is("monitor restore cfc1", true, fp.log.indexOf("ATCFC1\r") >= 0);
        is("monitor restore atsh", true, fp.log.indexOf("ATSH7E0\r") >= 0);
        is("monitor restore ask state", Elm.OK, r.state);
        is("monitor restore ask bytes", "0C 5E", hex(r.d));

        // 버퍼가 넘쳐 ATMA가 스스로 끝나면 monitoring()이 false가 되고, 다시 시작하면 이어서 듣는다
        FakeElm ff = new FakeElm("7E804410C0C5E", "BUFFER FULL", ">");
        em = new Elm(ff, new Elm.Log() {
            @Override public void line(String s) {}
        });
        em.monitorStart(false);
        is("monitor full line", "7E804410C0C5E", em.monitorLine(0));
        is("monitor full text", "BUFFER FULL", em.monitorLine(0));
        is("monitor full ends", null, em.monitorLine(0));
        is("monitor full inactive", false, em.monitoring());
        em.monitorStart(false);
        is("monitor restarted", true, em.monitoring());
        is("monitor restarted line", "7E804410C0C5E", em.monitorLine(0));
        // 스스로 끝난 '>'가 아직 안 읽힌 채 멈추면 '\r'를 보내지 않는다(ELM327은 앞 명령을 되풀이한다)
        int sent = ff.log.length();
        em.monitorStop();
        is("stop after self end sends nothing", sent, ff.log.length());
        is("stop after self end", false, em.monitoring());
        // 좁힌 필터, 전체 수신 필터 거절 시 물러남, 모두 거절
        ff = new FakeElm();
        em = new Elm(ff, silent());
        is("narrow filter", "7E8", em.monitorStart(true));
        is("narrow skips 7EX", true, ff.log.indexOf("ATCRA7EX") < 0);
        ff = new FakeElm();
        ff.rejected.add("ATCM000");
        em = new Elm(ff, silent());
        is("ATCM000 rejected uses ATCRA", "ALL", em.monitorStart(false));
        ff = new FakeElm();
        ff.rejected.add("ATCM000");
        ff.rejected.add("ATCRA");
        em = new Elm(ff, silent());
        is("ATCM000+ATCRA rejected uses ATAR", "ALL", em.monitorStart(false));
        ff = new FakeElm();
        ff.rejected.add("ATCM000");
        ff.rejected.add("ATCRA");
        ff.rejected.add("ATAR");
        em = new Elm(ff, silent());
        is("all reset refused falls to 7EX", "7EX", em.monitorStart(false));
        ff = new FakeElm();
        ff.rejected.add("ATCM000");
        ff.rejected.add("ATCRA");
        ff.rejected.add("ATAR");
        ff.rejected.add("ATCRA7EX");
        em = new Elm(ff, silent());
        is("wildcard refused", "7E8", em.monitorStart(false));
        ff = new FakeElm();
        ff.rejected.add("ATCM000");
        ff.rejected.add("ATCRA");
        ff.rejected.add("ATAR");
        ff.rejected.add("ATCRA7EX");
        ff.rejected.add("ATCRA7E8");
        em = new Elm(ff, silent());
        boolean threw = false;
        try {
            em.monitorStart(false);
        } catch (java.io.IOException x) {
            threw = true;
        }
        is("no filter, no ATMA", true, threw && ff.log.indexOf("ATMA") < 0 && !em.monitoring());

        // v3.4.3: ATCFC0 를 거부하면 ATMA에서 FC를 보낼 수 있으므로 엿듣기 자체를 시작하지 않는다
        FakeElm cf = new FakeElm();
        cf.rejected.add("ATCFC0");
        em = new Elm(cf, silent());
        boolean cfcThrew = false;
        try {
            em.monitorStart(false);
        } catch (java.io.IOException x) {
            cfcThrew = true;
        }
        is("ATCFC0 rejected throws", true, cfcThrew);
        is("ATCFC0 rejected no ATMA", true, cf.log.indexOf("ATMA") < 0);
        is("ATCFC0 rejected not monitoring", false, em.monitoring());
    }

    static Elm.Log silent() {
        return new Elm.Log() {
            @Override public void line(String s) {}
        };
    }

    /** ELM327 흉내: AT 명령에는 OK를, ATMA에는 미리 넣은 줄을, 멈춤 '\r'에는 '>'를 돌려준다. */
    static final class FakeElm implements Elm.Pipe {
        final java.util.ArrayDeque<Integer> in = new java.util.ArrayDeque<Integer>();
        final StringBuilder log = new StringBuilder();
        final String[] stream;
        final java.util.Set<String> rejected = new java.util.HashSet<String>();
        boolean monitoring;

        FakeElm(String... stream) {
            this.stream = stream;
        }

        void add(String s) {
            for (int i = 0; i < s.length(); i++) in.add(Integer.valueOf(s.charAt(i)));
        }

        @Override public void write(byte[] b) throws java.io.IOException {
            String s = new String(b, "US-ASCII");
            log.append(s);
            if (s.equals("ATMA\r")) {
                monitoring = true;
                for (String line : stream) add(line + "\r");
            } else if (monitoring && s.equals("\r")) {
                monitoring = false;
                add("\r>");
            } else if (rejected.contains(s.trim())) {
                add("?\r\r>");
            } else if (s.startsWith("AT")) {
                add("OK\r\r>");
            } else if (s.matches("(01|22)[0-9A-F]+\\r")) {
                add("7E804410C0C5E\r\r>");
            }
        }

        @Override public int read(int ms) {
            Integer c = in.poll();
            return c == null ? -1 : c.intValue();
        }
    }

    /** 다른 OBD 응답 엿듣기(Sniffer)와 능동↔엿듣기 전환 규칙(SniffGate). */
    static void sniff() {
        // 실제 21:07:34 로그의 22E0F1 응답(우리 요청)을 ATMA 줄처럼 먹인다
        String[] dpf = {"7E8102B62E0F1FFFFFF", "7E821FC001A8E49A300", "7E822030100004AC61B", "7E8239D688447131800",
            "7E8248FFF0010000100", "7E8251708030000F4F7", "7E82600035555555555"};
        Sniffer s = new Sniffer();
        Sniffer.Msg m = null;
        for (int i = 0; i < dpf.length; i++) m = s.feed(dpf[i], 1000 + i);
        is("sniff dpf key", Obd.DPF, m == null ? null : Integer.valueOf(m.key));
        eq("sniff dpf len", 40, m == null ? -1 : m.d.length);
        eq("sniff dpf iat raw", 71, m == null ? -1 : m.d[20] & 255);
        eq("sniff dpf dp raw", 23, m == null ? -1 : m.d[31] & 255);
        eq("sniff dpf dt raw", 8, m == null ? -1 : m.d[32] & 255);
        is("sniff obd activity", true, s.activity());

        // 공백이 있는 ATMA 형식(ATS1)과 소문자도 같은 결과
        Sniffer s1 = new Sniffer();
        Sniffer.Msg sm = s1.feed("7e8 04 41 0c 0c 5e", 10);
        is("sniff spaced key", Obd.RPM, sm == null ? null : Integer.valueOf(sm.key));
        is("sniff spaced bytes", "0C 5E", sm == null ? null : hex(sm.d));
        is("sniff spaced activity", true, s1.activity());

        // 다른 진단기의 22ED01 응답(21:07:34 로그): 대기압 값이 우리 Model에 그대로 들어간다
        String[] baro = {"7E8102562ED01FFFF7E", "7E821F8001A37298E49", "7E82247A3A000251300", "7E8230F189000FF1A00",
            "7E824024AC778FF1E03", "7E82500001D55555555"};
        Sniffer sb = new Sniffer();
        m = null;
        for (int i = 0; i < baro.length; i++) m = sb.feed(baro[i], 2000 + i);
        is("sniff 22ED01 key", Obd.BARO, m == null ? null : Integer.valueOf(m.key));
        eq("sniff 22ED01 len", 34, m == null ? -1 : m.d.length);
        eq("sniff 22ED01 d9", 0x49, m == null ? -1 : m.d[9] & 255);
        Model fm = new Model();
        if (m != null) fm.frame(m.key, m.d, 2000);
        near("sniff 22ED01 baro", 0x49 * 13.72549, fm.shown("baro"), 1e-4);

        // 21:07:35 로그: 우리 0133 응답 뒤에 남의 0104 단일 응답과 22ED05 멀티프레임이 섞인 경우
        Sniffer smx = new Sniffer();
        java.util.ArrayList<Integer> got = new java.util.ArrayList<Integer>();
        java.util.ArrayList<Sniffer.Msg> msgs = new java.util.ArrayList<Sniffer.Msg>();
        String[] mixed = {"7E803413365", "7E803410465", "7E8102462ED05BCF3FF", "7E821F800FF00000000",
            "7E82200000000000000", "7E823001F151F15FF00", "7E82400007F0616020E", "7E82519015555555555"};
        for (int i = 0; i < mixed.length; i++) {
            Sniffer.Msg x = smx.feed(mixed[i], 3000 + i);
            if (x != null) {
                got.add(x.key);
                msgs.add(x);
            }
        }
        is("sniff mixed count", 3, got.size());
        is("sniff mixed first 0133", Obd.BARO_STD, got.size() > 0 ? got.get(0) : null);
        is("sniff mixed second 0104", 0x10004, got.size() > 1 ? got.get(1) : null);
        is("sniff mixed third 22ED05", 0x22ED05, got.size() > 2 ? got.get(2) : null);
        is("sniff mixed 0133 bytes", "65", msgs.size() > 0 ? hex(msgs.get(0).d) : null);
        is("sniff mixed 0104 bytes", "65", msgs.size() > 1 ? hex(msgs.get(1).d) : null);
        eq("sniff mixed 22ED05 len", 33, msgs.size() > 2 ? msgs.get(2).d.length : -1);
        Model ctm = new Model();
        if (msgs.size() > 2) {
            ctm.frame(msgs.get(2).key, msgs.get(2).d, 3000);
            near("sniff 22ED05 crank torque", (msgs.get(2).d[30] & 255) * 600.0 / 255, ctm.shown("ctq"), 1e-6);
        }

        // 21:07:33 probe 0140 로그: 남의 22ED29 멀티프레임(0F=15바이트)과 0104
        Sniffer sp = new Sniffer();
        got.clear();
        msgs.clear();
        String[] probe = {"7E8100F62ED29079300", "7E8210000003D0E3BDB", "7E822944F5555555555", "7E803410469"};
        for (int i = 0; i < probe.length; i++) {
            Sniffer.Msg x = sp.feed(probe[i], 4000 + i);
            if (x != null) {
                got.add(x.key);
                msgs.add(x);
            }
        }
        is("sniff 22ED29 count", 2, got.size());
        is("sniff 22ED29 key", 0x22ED29, got.size() > 0 ? got.get(0) : null);
        eq("sniff 22ED29 len", 12, msgs.size() > 0 ? msgs.get(0).d.length : -1);
        if (msgs.size() > 0) {
            Model slm = new Model();
            slm.frame(msgs.get(0).key, msgs.get(0).d, 4000);
            int sr = ((msgs.get(0).d[0] & 255) << 8) | (msgs.get(0).d[1] & 255);
            near("sniff 22ED29 sulfur mg", sr * .15259, slm.shown("sulfur"), 1e-6);
        }
        is("sniff 22ED29+0104", 0x10004, got.size() > 1 ? got.get(1) : null);

        // 12:30 로그 22B002 응답: 연료 58.5 L · 계기전압 14.22 V · 누적거리 213093 km
        Sniffer sf = new Sniffer();
        String[] fuel = {"7CE100F62B002E00000", "7CE210075B603406500", "7CE2200000000000000"};
        Sniffer.Msg fm2 = null;
        for (int i = 0; i < fuel.length; i++) fm2 = sf.feed(fuel[i], 4100 + i);
        is("sniff 22B002 key", Obd.FUEL, fm2 == null ? null : Integer.valueOf(fm2.key));
        eq("sniff 22B002 len", 12, fm2 == null ? -1 : fm2.d.length);
        if (fm2 != null) {
            Model bm = new Model();
            bm.frame(fm2.key, fm2.d, 4100);
            near("sniff 22B002 fuel L", fm2.d[4] * .5, bm.shown("left"), 1e-9);
            near("sniff 22B002 cluster V", (fm2.d[5] & 255) / 12.8, bm.shown("bv"), 1e-6);
            int odoRaw = ((fm2.d[6] & 255) << 16) | ((fm2.d[7] & 255) << 8) | (fm2.d[8] & 255);
            near("sniff 22B002 odo", odoRaw, bm.shown("odo"), 1e-6);
        }

        // OBD가 아닌 차량 CAN(545 …)은 무시하고, OBD 요청(7E0 02 01 0C)은 활동으로만 센다
        Sniffer se = new Sniffer();
        is("sniff non-obd ignored", null, se.feed("545E0001A0080000000", 5000));
        is("sniff non-obd activity", false, se.activity());
        is("sniff request no msg", null, se.feed("7E002010C0000000000", 5010));
        is("sniff request activity", true, se.activity());
        is("sniff activityLine req", true, Sniffer.activityLine("7E002010C0000000000"));
        is("sniff activityLine car", false, Sniffer.activityLine("545E0001A0080000000"));
        is("sniff activityLine cf", true, Sniffer.activityLine("7E821F8001A37298E49"));
        is("sniff orphan cf no msg", null, se.feed("7E821F8001A37298E49", 5020));
        is("sniff orphan cf activity", true, se.activity());

        // 이어짐 번호가 틀리면 버리고, 새 첫 프레임부터 다시 맞춘다
        Sniffer sq = new Sniffer();
        is("sniff ff open", null, sq.feed(baro[0], 6000));
        is("sniff wrong seq", null, sq.feed("7E82247A3A000251300", 6001));
        is("sniff orphan cf after drop", null, sq.feed(baro[1], 6002));
        Sniffer.Msg q = null;
        for (int i = 0; i < baro.length; i++) q = sq.feed(baro[i], 6010 + i);
        is("sniff after wrong seq key", Obd.BARO, q == null ? null : Integer.valueOf(q.key));
        eq("sniff after wrong seq len", 34, q == null ? -1 : q.d.length);

        // 3초 넘게 끊긴 조립 버퍼는 버린다
        Sniffer st = new Sniffer();
        is("sniff stale open", null, st.feed(baro[0], 7000));
        is("sniff stale cf ignored", null, st.feed(baro[1], 11001));
        is("sniff stale fresh ff", null, st.feed(baro[0], 11002));
        Sniffer.Msg sm2 = null;
        for (int i = 1; i < baro.length; i++) sm2 = st.feed(baro[i], 11003 + i);
        is("sniff stale reassembled", Obd.BARO, sm2 == null ? null : Integer.valueOf(sm2.key));

        // 7E8(ECM)와 7E9(TCU) 멀티프레임이 프레임 단위로 섞여도 헤더별로 따로 맞춘다
        String[] atf = {"7E9102A6201A0FFFFC0", "7E921000C480000000C", "7E92200000067000008", "7E9234CAB070B0001FF",
            "7E924C0C01C0032CB00", "7E92500000000000000", "7E92600AAAAAAAAAAAA"};
        Sniffer si = new Sniffer();
        got.clear();
        for (int i = 0; i < dpf.length; i++) {
            Sniffer.Msg x = si.feed(dpf[i], 8000 + i * 2);
            if (x != null) got.add(x.key);
            x = si.feed(atf[i], 8001 + i * 2);
            if (x != null) got.add(x.key);
        }
        is("sniff interleaved count", 2, got.size());
        is("sniff interleaved contains dpf", true, got.contains(Obd.DPF));
        is("sniff interleaved contains atf", true, got.contains(Obd.ATF));

        // ---- SniffGate v3.4.3: 시작/주기 무송신 엿보기와 고정 엿듣기(재시도 없음)
        SniffGate g = new SniffGate();
        g.beginCheck(1000);
        is("gate initial check", true, g.checking());
        is("gate check until", 1000 + SniffGate.CHECK_MS, g.checkUntil());
        is("gate checking not checkDue", false, g.checkDue(1000 + SniffGate.CHECK_MS));
        g.checkDone(1000 + SniffGate.CHECK_MS);
        is("gate active after empty check", SniffGate.ACTIVE, g.state());
        is("gate early next check", 1000 + SniffGate.CHECK_MS + SniffGate.EARLY_EVERY_MS, g.nextCheckAt());
        is("gate early not due", false, g.checkDue(1000 + SniffGate.CHECK_MS + SniffGate.EARLY_EVERY_MS - 1));
        is("gate early due", true, g.checkDue(1000 + SniffGate.CHECK_MS + SniffGate.EARLY_EVERY_MS));
        long t2 = 1000 + SniffGate.CHECK_MS + SniffGate.EARLY_EVERY_MS;
        g.beginCheck(t2);
        is("gate check activity switches", true, g.checkActivity(t2 + 10));
        is("gate check activity sniffing", true, g.sniffing());
        is("gate check activity sniffAt", t2 + 10, g.sniffAt());
        g.checkDone(t2 + SniffGate.CHECK_MS); // ignored after lock
        is("gate sniff stays after checkDone", true, g.sniffing());
        is("gate sniff never checkDue", false, g.checkDue(999999));
        // 초기 3분이 지나면 엿보기 주기가 15초로 늘어난다
        SniffGate e2 = new SniffGate();
        e2.beginCheck(500000);
        e2.checkDone(500000 + SniffGate.CHECK_MS);
        e2.beginCheck(e2.nextCheckAt());
        long lateDone = 500000 + SniffGate.EARLY_MS;
        e2.checkDone(lateDone);
        is("gate late interval", SniffGate.EVERY_MS, e2.nextCheckAt() - lateDone);
        // 엿보기 중 응답 2줄은 다른 진단기로 보고, 1줄(늦게 온 우리 응답)은 무시하는 것은 checkLine 쪽 규칙
        SniffGate z = new SniffGate();
        is("gate checkActivity from active false", false, z.checkActivity(100));
        z.beginCheck(100);
        is("gate checkActivity from check true", true, z.checkActivity(200));
        is("gate checkActivity second false", false, z.checkActivity(300));
        // 다른 진단기 요청 줄 판별: 요청만 true, 응답·이어짐·일반 CAN은 false
        is("req 7E0 010C", true, Sniffer.requestLine("7E002010C"));
        is("req 7E0 22ED01", true, Sniffer.requestLine("7E00322ED01"));
        is("req spaced 0105", true, Sniffer.requestLine("7E0 02 01 05"));
        is("req 7E1 2201A0", true, Sniffer.requestLine("7E1032201A0"));
        is("resp 010C false", false, Sniffer.requestLine("7E804410C0C5E"));
        is("resp first frame false", false, Sniffer.requestLine("7E8102562ED01FFFF7E"));
        is("resp continuation false", false, Sniffer.requestLine("7E821F8001A37298E49"));
        is("req CAN false", false, Sniffer.requestLine("316051B580C00000000"));
    }

    static String hex(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (byte x : d) b.append(b.length() == 0 ? "" : " ").append(String.format("%02X", x & 255));
        return b.toString();
    }

    static void maint() {
        Maint m = Maint.all()[0];
        int now = 2026 * 12 + 11;
        is("no record", null, m.left(84210, now));
        m.last = 75000;
        m.at = 2026 * 12 + 2;
        Maint.Left l = m.left(84210, now);
        is("km first", true, l.km);
        eq("km left", 790, l.value);
        eq("months left", 3, l.other);
        is("soon", true, l.soon);
        is("late", false, l.late);
        l = m.left(85500, now);
        eq("over", -500, l.value);
        is("late", true, l.late);
        l = m.left(76000, now);
        is("months first", false, l.km);
        eq("months", 3, l.value);
        l = m.left(-1, now);
        is("no odometer", false, l.km || l.hasOther);
        l = m.left(84210, 0);
        is("no clock", true, l.km && !l.hasOther);
        m.every = 0;
        m.months = 0;
        is("no interval", null, m.left(84210, now));
    }

    static void text() {
        is("dec", "14.4", Fmt.dec(14.375, 1));
        is("neg", "−3.5", Fmt.dec(-3.46, 1));
        is("neg zero", "0.00", Fmt.dec(-.004, 2));
        is("signed", "+0.62", Fmt.signed(.619, 2));
        is("signed zero", "0.00", Fmt.signed(.004, 2));
        is("comma", "1,234,567", Fmt.comma(1234567));
        is("comma 3", "999", Fmt.comma(999));
        is("comma neg", "−1,000", Fmt.comma(-1000));
        is("num", "0.04608", Fmt.num(.04608));
        is("num int", "256", Fmt.num(256));
        is("num neg", "−48", Fmt.num(-48));
        is("num zero", "0", Fmt.num(0));
        is("hm", "1:05", Fmt.hm(65 * 60000 + 59000));
        is("hex", "0A", Fmt.hex2(10));
        eq("items", 53, Items.ALL.size());
    }

    static String num(double v, int k) {
        StringBuilder b = new StringBuilder();
        Drive.num(b, v, k);
        return b.toString();
    }

    static void drive() {
        Model m = new Model();
        StringBuilder b = new StringBuilder();
        Drive.row(b, "d,t", null, m);
        String[] h = Drive.header().trim().split(",", -1), r = b.toString().split(",", -1);
        eq("columns", h.length, r.length);
        eq("columns without diagnostics", 8 + 53, h.length);
        for (int i = 2; i < r.length; i++) is("blank " + h[i], "", r[i].trim());
        feed(m, OK, 1000);
        m.tick(1000);
        Drive.Fix f = new Drive.Fix();
        f.lat = 37.1234567;
        f.lon = -127.5;
        b.setLength(0);
        Drive.row(b, "2026-12-28,10:00:00", f, m);
        r = b.toString().split(",", -1);
        String[] want = {"2026-12-28", "10:00:00", "37.123457", "-127.5", "", "", "", ""};
        for (int i = 0; i < want.length; i++) is(h[i], want[i], r[i]);
        for (int i = 8; i < h.length; i++) {
            if (h[i].startsWith("회전수")) is(h[i], "1850", r[i]);
            if (h[i].startsWith("변속")) is(h[i], "D", r[i]);
            if (h[i].startsWith("재생 여부")) is(h[i], "", r[i]);   // 예시 신호의 재생 칸은 "값 없음"(3)이다
            if (h[i].startsWith("배터리 전류")) is(h[i], "6.5", r[i]);
            if (h[i].startsWith("순간")) is(h[i], "4.285", r[i]);
        }
        is("one line", true, b.indexOf("\r\n") == b.length() - 2);
        is("num", "0.05", num(.05, 3));
        is("num", "-0.001", num(-.0012, 3));
        is("num", "0", num(-.0002, 3));
        is("num", "12.34", num(12.34, 3));
        is("num", "1000", num(999.9996, 3));
        is("num", "", num(Double.NaN, 3));
        State s = new State();
        Properties p = new Properties();
        s.save(p);
        is("log on", true, State.load(p).log);
        s.log = false;
        s.save(p);
        is("log off", false, State.load(p).log);
        is("log default", true, State.load(new Properties()).log);

        // UI 강화 효과: 저장·기본값과 수치 계산(오름/내림, 강조 정도, 호흡)
        is("fx default off", false, State.load(new Properties()).uiFx);
        s.uiFx = true;
        s.save(p);
        is("fx saved on", true, State.load(p).uiFx);
        s.uiFx = false;
        s.save(p);
        is("fx saved off", false, State.load(p).uiFx);
        eq("fx pulse start", 0, UiFx.pulse(0));
        near("fx pulse mid", 1, UiFx.pulse(UiFx.PULSE_MS / 2), 1e-9);
        eq("fx pulse wraps", 0, UiFx.pulse(UiFx.PULSE_MS));
        is("fx trend up", UiFx.UP, UiFx.trend(10, UiFx.RPM_STEP));
        is("fx trend down", UiFx.DOWN, UiFx.trend(-10, UiFx.RPM_STEP));
        is("fx trend small flat", UiFx.FLAT, UiFx.trend(2, UiFx.RPM_STEP));
        is("fx trend nan flat", UiFx.FLAT, UiFx.trend(Double.NaN, UiFx.RPM_STEP));
        near("fx rate half", .5, UiFx.rate(60, UiFx.RPM_FULL), 1e-9);
        eq("fx rate cap", 1, UiFx.rate(-999, UiFx.RPM_FULL));
        eq("fx rpm heat low", 0, UiFx.rpmHeat(2000));
        near("fx rpm heat mid", .5, UiFx.rpmHeat(2850), 1e-9);
        eq("fx rpm heat top", 1, UiFx.rpmHeat(3600));
        eq("fx hot at", .6, UiFx.HOT_AT);
        eq("fx rpm heat nan", 0, UiFx.rpmHeat(Double.NaN));
        eq("fx rpm level 2199", UiFx.CALM, UiFx.rpmLevel(2199));
        eq("fx rpm level 2200", UiFx.WARM, UiFx.rpmLevel(2200));
        eq("fx rpm level 2999", UiFx.WARM, UiFx.rpmLevel(2999));
        eq("fx rpm level 3000", UiFx.HOT, UiFx.rpmLevel(3000));
        eq("fx rpm level nan", UiFx.CALM, UiFx.rpmLevel(Double.NaN));
        eq("fx soot level 12", UiFx.CALM, UiFx.sootLevel(12));
        eq("fx soot level 15.9", UiFx.WARM, UiFx.sootLevel(15.9));
        eq("fx soot level 16", UiFx.HOT, UiFx.sootLevel(16));
        eq("fx soot level nan", UiFx.CALM, UiFx.sootLevel(Double.NaN));
        eq("fx boost heat vacuum", 0, UiFx.boostHeat(-.4));
        near("fx boost heat mid", .5, UiFx.boostHeat(1.15), 1e-9);
        eq("fx boost heat top", 1, UiFx.boostHeat(1.6));
        eq("fx soot heat low", 0, UiFx.sootHeat(10));
        near("fx soot heat mid", .5, UiFx.sootHeat(15), 1e-9);
        eq("fx soot heat top", 1, UiFx.sootHeat(19));
        eq("fx soot regen line", 16, UiFx.SOOT_REGEN);
        eq("fx cool cold", UiFx.COOL_COLD, UiFx.coolLevel(84));
        eq("fx cool 85 normal", UiFx.COOL_NORMAL, UiFx.coolLevel(85));
        eq("fx cool 90 normal", UiFx.COOL_NORMAL, UiFx.coolLevel(90));
        eq("fx cool 95 normal", UiFx.COOL_NORMAL, UiFx.coolLevel(95));
        eq("fx cool 96 warm", UiFx.COOL_WARM, UiFx.coolLevel(96));
        eq("fx cool 104 warm", UiFx.COOL_WARM, UiFx.coolLevel(104));
        eq("fx cool 105 hot", UiFx.COOL_HOT, UiFx.coolLevel(105));
        eq("fx cool 110 hot", UiFx.COOL_HOT, UiFx.coolLevel(110));
        eq("fx cool nan normal", UiFx.COOL_NORMAL, UiFx.coolLevel(Double.NaN));
        eq("fx mix black", 0xff000000, UiFx.mix(0xff000000, 0xffffffff, 0));
        eq("fx mix white", 0xffffffff, UiFx.mix(0xff000000, 0xffffffff, 1));
        eq("fx mix half", 0xff808080, UiFx.mix(0xff000000, 0xffffffff, .5));
        eq("fx mix channels", 0xff305070, UiFx.mix(0xff204060, 0xff406080, .5));
        eq("fx eco none zero", UiFx.ECO_NONE, UiFx.ecoLevel(0, 10));
        eq("fx eco none nan", UiFx.ECO_NONE, UiFx.ecoLevel(Double.NaN, 10));
        eq("fx eco none avg", UiFx.ECO_NONE, UiFx.ecoLevel(10, 0));
        eq("fx eco top", UiFx.ECO_TOP, UiFx.ecoLevel(12, 10));
        eq("fx eco good", UiFx.ECO_GOOD, UiFx.ecoLevel(11.4, 10));
        eq("fx eco good edge", UiFx.ECO_GOOD, UiFx.ecoLevel(10, 10));
        eq("fx eco low", UiFx.ECO_LOW, UiFx.ecoLevel(5, 10));
        eq("fx eco poor", UiFx.ECO_POOR, UiFx.ecoLevel(4.9, 10));

        // 자동 화면 설정 저장·기본값
        is("auto default off", false, State.load(new Properties()).autoShow);
        s.autoShow = true;
        s.save(p);
        is("auto not restored", false, State.load(p).autoShow);
        p.setProperty("autoshow", "true");
        is("auto old file ignored", false, State.load(p).autoShow);
        s.autoShow = false;
        s.save(p);
        is("auto saved off", false, State.load(p).autoShow);
    }

    interface Rpm { double at(double sec); }

    /** 4fps로 그리고 0.7초마다 새 회전수가 올 때의 색을 글자로 돌려준다. '.' 평소, U 오름, D 내림, W 주황, H 빨강. */
    static String tones(Rpm f, double from, double to) {
        RpmTone r = new RpmTone();
        StringBuilder b = new StringBuilder();
        double cur = f.at(0), next = 0;
        for (int k = 0; k * .25 < to; k++) {
            double s = k * .25;
            if (s >= next) {
                cur = f.at(s);
                next += .7;
            }
            char c = ".UDWH".charAt(r.update(cur, 1000 + k * 250));
            if (s >= from) b.append(c);
        }
        return b.toString();
    }

    /** 회전수 색이 깜빡이지 않는지, 시동 켜짐을 바르게 찾는지. */
    static void tone() {
        is("tone accel 200 solid", "", tones(new Rpm() { public double at(double s) { return 800 + 200 * s; } }, 1, 6.5).replace("U", ""));
        is("tone accel 80 solid", "", tones(new Rpm() { public double at(double s) { return 1000 + 80 * s; } }, 2, 14).replace("U", ""));
        is("tone decel 200 solid", "", tones(new Rpm() { public double at(double s) { return 2050 - 200 * s; } }, 1, 6).replace("D", ""));
        is("tone jitter calm", "", tones(new Rpm() { public double at(double s) { return 1800 + 25 * Math.sin(s * 3.1); } }, 0, 60).replace(".", ""));
        is("tone square jitter calm", "", tones(new Rpm() { public double at(double s) { return 1800 + ((int) (s / .7 + .01) % 2 == 0 ? 25 : -25); } }, 0, 60).replace(".", ""));
        // 경계에서 오르내려도 어떤 색이든 1초(4장)보다 짧게 비치지 않는다
        String e = tones(new Rpm() { public double at(double s) { return 2200 + 20 * Math.sin(s * 3.1); } }, 0, 60);
        is("tone 2200 edge has orange", true, e.indexOf('W') >= 0);
        is("tone 2200 orange never short", false, java.util.regex.Pattern.compile("\\.W{1,3}\\.").matcher(e).find());
        is("tone accel ends", ".", tones(new Rpm() { public double at(double s) { return 1000 + 200 * Math.min(s, 3); } }, 5.75, 6));
        RpmTone r = new RpmTone();
        eq("tone hot now", RpmTone.HOT, r.update(3000, 1000));
        eq("tone hot held", RpmTone.HOT, r.update(2950, 1250));
        eq("tone hot hold", RpmTone.HOT, r.update(2950, 1750));
        eq("tone hot released", RpmTone.WARM, r.update(2950, 2000));
        eq("tone big drop at once", RpmTone.DOWN, r.update(1500, 2250));
        eq("tone nan", RpmTone.NONE, r.update(Double.NaN, 2500));

        IgnWatch g = new IgnWatch();
        is("ign unknown", false, g.started(IgnWatch.UNKNOWN, 0));
        is("ign first on", true, g.started(IgnWatch.ON, 1000));
        is("ign stays", false, g.started(IgnWatch.ON, 1250));
        is("ign short hole", false, g.started(IgnWatch.UNKNOWN, 5000));
        is("ign after short hole", false, g.started(IgnWatch.ON, 11250));
        is("ign single off glitch ignored", false, g.started(IgnWatch.OFF, 11500));
        is("ign on after glitch stays", false, g.started(IgnWatch.ON, 11750));
        is("ign off first sample", false, g.started(IgnWatch.OFF, 12000));
        is("ign off confirmed", false, g.started(IgnWatch.OFF, 12250));
        is("ign on again", true, g.started(IgnWatch.ON, 12500));
        is("ign on stays again", false, g.started(IgnWatch.ON, 12750));
        is("ign unknown gap", false, g.started(IgnWatch.UNKNOWN, 20000));
        is("ign long hole", true, g.started(IgnWatch.ON, 72750));
    }

    /** 자동 화면: 설정에서 켜면 10초 안에 설정을 나가거나 10초가 지나면 주행→DPF→에코→타이어 5초 순환, 페이지 선택 시 꺼짐. */
    static void auto() {
        AutoShow a = new AutoShow();
        is("auto starts off", false, a.on());
        is("auto inactive when off", false, a.active());
        is("auto off keeps tab", 3, a.tick(99999, 3, 4, false));

        // 설정 페이지(4)에서 켠 뒤 10초가 지나면 주행부터 시작한다
        a.set(true, 1000);
        is("auto on", true, a.on());
        is("auto inactive right after on", false, a.active());
        is("auto settings holds before 10s", 4, a.tick(10999, 4, 4, false));
        is("auto settings starts after 10s", 0, a.tick(11000, 4, 4, false));
        is("auto settings started", true, a.active());
        is("auto settings next dpf", 1, a.tick(16000, 0, 4, false));
        is("auto next eco", 2, a.tick(21000, 1, 4, false));
        is("auto next tyre", 3, a.tick(26000, 2, 4, false));
        is("auto next drive", 0, a.tick(31000, 3, 4, false));

        // 순환 중 사용자가 페이지를 고르면 즉시 꺼진다
        is("auto pick active", true, a.pick(31500));
        is("auto pick turns off", false, a.on());
        is("auto pick inactive", false, a.active());
        is("auto after pick stays", 3, a.tick(100000, 3, 4, false));

        // 설정을 나가면 그 페이지부터 순환 시작(첫 전환은 5초 뒤)
        a = new AutoShow();
        a.set(true, 1000);
        is("auto leave same no start", false, a.leave(4, 4, 2000, 4));
        is("auto leave from other no start", false, a.leave(1, 2, 2000, 4));
        is("auto leave starts", true, a.leave(4, 1, 2000, 4));
        is("auto leave active", true, a.active());
        is("auto leave holds 5s", 1, a.tick(6999, 1, 4, false));
        is("auto leave next eco", 2, a.tick(7000, 1, 4, false));

        // 순환 밖 페이지로 나가도 다음 전환은 주행(0)
        a = new AutoShow();
        a.set(true, 1000);
        is("auto leave other starts", true, a.leave(4, 9, 2000, 4));
        is("auto leave noncycle next", 0, a.tick(7000, 9, 4, false));

        // 10초 대기는 설정 페이지에서만. 다른 페이지에 켜져 있으면(부팅 등) 바로 순환한다
        a = new AutoShow();
        a.set(true, 1000);
        is("auto non-settings starts now", 1, a.tick(2000, 1, 4, false));
        is("auto non-settings active", true, a.active());
        is("auto non-settings next eco", 2, a.tick(7000, 1, 4, false));

        // 수정 창·숫자판(overlay)이 열려 있으면 시작하지 않고, 닫은 뒤 다시 10초를 센다
        a = new AutoShow();
        a.set(true, 1000);
        is("auto overlay blocks start", 4, a.tick(12000, 4, 4, true));
        is("auto overlay inactive", false, a.active());
        is("auto overlay still waits after close", 4, a.tick(12000, 4, 4, false));
        is("auto overlay starts 10s after close", 0, a.tick(22000, 4, 4, false));
        is("auto overlay started", true, a.active());
        is("auto overlay next dpf", 1, a.tick(27000, 0, 4, false));

        // 0에서 켠 경우와, 순환 중 오버레이가 열리면 그동안 페이지를 넘기지 않는다
        a = new AutoShow();
        a.set(true, 0);
        is("auto zero waits before 10s", 4, a.tick(9999, 4, 4, false));
        is("auto zero starts after 10s", 0, a.tick(10000, 4, 4, false));
        a = new AutoShow();
        a.set(true, 1000);
        a.leave(4, 0, 2000, 4);
        is("auto active overlay holds page", 0, a.tick(7000, 0, 4, true));
        is("auto active overlay restarts 5s", 0, a.tick(7500, 0, 4, false));
        is("auto active overlay then next", 1, a.tick(12500, 0, 4, false));

        // 끄면 순환하지 않는다
        a.set(false, 20000);
        is("auto set off", false, a.on());
        is("auto set off active", false, a.active());
        is("auto set off tick stays", 2, a.tick(999999, 2, 4, false));
        is("auto pick when off false", false, a.pick(1000000));
        is("auto cycle 4 false", false, AutoShow.cycle(4));
        is("auto cycle 0 true", true, AutoShow.cycle(0));
        is("auto next from noncycle", 0, AutoShow.next(4));
        is("auto next from tyre", 0, AutoShow.next(3));
    }

    /** v3.4.8: 테마(페이지 구성) - 분석 5탭 / F1 게이지 2탭 / 시계 3탭. */
    static void theme() {
        is("theme keys", 3, Theme.KEYS.length);
        is("theme names analyze", "분석 테마", Theme.name(Theme.ANALYZE));
        is("theme names f1", "F1 테마", Theme.name(Theme.F1));
        is("theme names clock", "시계 테마", Theme.name(Theme.CLOCK));
        is("theme unknown falls back to analyze name", "분석 테마", Theme.name("nope"));
        is("theme null falls back to analyze name", "분석 테마", Theme.name(null));

        // 분석 테마: 기존 5페이지 그대로
        int[] a = Theme.pages(Theme.ANALYZE);
        is("analyze 5 pages", 5, a.length);
        is("analyze page0 drive", Theme.PAGE_DRIVE, a[0]);
        is("analyze page4 sig", Theme.PAGE_SIG, a[4]);
        is("analyze tabs 5", 5, Theme.tabs(Theme.ANALYZE).length);
        is("analyze first drive", Theme.PAGE_DRIVE, Theme.first(Theme.ANALYZE));
        is("analyze indexOf sig", 4, Theme.indexOf(Theme.ANALYZE, Theme.PAGE_SIG));
        is("analyze indexOf f1 page -1", -1, Theme.indexOf(Theme.ANALYZE, Theme.PAGE_F1_DRIVE));

        // F1 테마: 게이지(1번) + 최근 3분 속도/RPM 추이 그래프(2번) + 다이노 그래프(3번) + 설정(신호 확인).
        // 하단 탭바 대신 맨 위 왼쪽 F1 버튼으로 1→2→3→1 로 돌고, 구석의 설정 버튼으로 들어간다.
        int[] f = Theme.pages(Theme.F1);
        is("f1 4 pages", 4, f.length);
        is("f1 page0 f1 drive", Theme.PAGE_F1_DRIVE, f[0]);
        is("f1 page1 f1 trace", Theme.PAGE_F1_TRACE, f[1]);
        is("f1 page2 f1 dyno", Theme.PAGE_F1_DYNO, f[2]);
        is("f1 page3 sig", Theme.PAGE_SIG, f[3]);
        is("f1 tabs 4", 4, Theme.tabs(Theme.F1).length);
        is("f1 tab0 게이지", "게이지", Theme.tabs(Theme.F1)[0]);
        is("f1 tab1 추이", "추이", Theme.tabs(Theme.F1)[1]);
        is("f1 tab2 다이노", "다이노", Theme.tabs(Theme.F1)[2]);
        is("f1 tab3 설정", "설정", Theme.tabs(Theme.F1)[3]);
        is("f1 first f1 drive", Theme.PAGE_F1_DRIVE, Theme.first(Theme.F1));
        is("f1 has no eco", -1, Theme.indexOf(Theme.F1, Theme.PAGE_ECO));
        is("f1 has trace page", 1, Theme.indexOf(Theme.F1, Theme.PAGE_F1_TRACE));
        is("f1 has dyno page", 2, Theme.indexOf(Theme.F1, Theme.PAGE_F1_DYNO));
        is("f1 has settings page", 3, Theme.indexOf(Theme.F1, Theme.PAGE_SIG));
        is("f1 trace cycles true", true, Theme.cycles(Theme.F1, Theme.PAGE_F1_TRACE));
        is("f1 dyno cycles true", true, Theme.cycles(Theme.F1, Theme.PAGE_F1_DYNO));
        is("f1 settings cycles false", false, Theme.cycles(Theme.F1, Theme.PAGE_SIG));
        is("f1 next page1 is trace", Theme.PAGE_F1_TRACE, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_DRIVE));
        is("f1 next page2 is dyno", Theme.PAGE_F1_DYNO, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_TRACE));
        is("f1 next page3 is gauge", Theme.PAGE_F1_DRIVE, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_DYNO));

        // 시계 테마: 시계·주행·DPF 3페이지
        int[] c = Theme.pages(Theme.CLOCK);
        is("clock 4 pages", 4, c.length);
        is("clock page0 clock", Theme.PAGE_CLOCK, c[0]);
        is("clock page1 drive", Theme.PAGE_DRIVE, c[1]);
        is("clock page2 dpf", Theme.PAGE_DPF, c[2]);
        is("clock page3 sig", Theme.PAGE_SIG, c[3]);
        is("clock tabs 4", 4, Theme.tabs(Theme.CLOCK).length);
        is("clock tab0 시계", "시계", Theme.tabs(Theme.CLOCK)[0]);
        is("clock tab3 설정", "설정", Theme.tabs(Theme.CLOCK)[3]);
        is("clock first clock page", Theme.PAGE_CLOCK, Theme.first(Theme.CLOCK));
        is("clock has sig", 3, Theme.indexOf(Theme.CLOCK, Theme.PAGE_SIG));
        is("clock sig not cycled", false, Theme.cycles(Theme.CLOCK, Theme.PAGE_SIG));

        // 자동 화면 순환 대상/다음 페이지
        is("auto analyze drive cycles", true, Theme.cycles(Theme.ANALYZE, Theme.PAGE_DRIVE));
        is("auto analyze drive next dpf", Theme.PAGE_DPF, Theme.nextAuto(Theme.ANALYZE, Theme.PAGE_DRIVE));
        is("auto analyze f1 page not cycles", false, Theme.cycles(Theme.ANALYZE, Theme.PAGE_F1_DRIVE));
        is("auto f1 drive cycles", true, Theme.cycles(Theme.F1, Theme.PAGE_F1_DRIVE));
        is("auto f1 trace cycles", true, Theme.cycles(Theme.F1, Theme.PAGE_F1_TRACE));
        is("auto f1 dyno cycles", true, Theme.cycles(Theme.F1, Theme.PAGE_F1_DYNO));
        is("auto f1 drive next trace", Theme.PAGE_F1_TRACE, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_DRIVE));
        is("auto f1 trace next dyno", Theme.PAGE_F1_DYNO, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_TRACE));
        is("auto f1 dyno next drive", Theme.PAGE_F1_DRIVE, Theme.nextAuto(Theme.F1, Theme.PAGE_F1_DYNO));
        is("auto f1 plain drive not cycles", false, Theme.cycles(Theme.F1, Theme.PAGE_DRIVE));
        is("auto clock drive cycles", true, Theme.cycles(Theme.CLOCK, Theme.PAGE_DRIVE));
        is("auto clock drive next dpf", Theme.PAGE_DPF, Theme.nextAuto(Theme.CLOCK, Theme.PAGE_DRIVE));
        is("auto clock dpf next drive", Theme.PAGE_DRIVE, Theme.nextAuto(Theme.CLOCK, Theme.PAGE_DPF));
        is("auto clock clock page not cycles", false, Theme.cycles(Theme.CLOCK, Theme.PAGE_CLOCK));
        is("auto clock first clock page", Theme.PAGE_CLOCK, Theme.autoFirst(Theme.CLOCK));
        is("auto f1 first f1 drive", Theme.PAGE_F1_DRIVE, Theme.autoFirst(Theme.F1));
        is("auto analyze first drive", Theme.PAGE_DRIVE, Theme.autoFirst(Theme.ANALYZE));

        // 테마별 자동 순환: Next 구현이 넘어가면 그 테마 페이지 안에서만 돈다
        AutoShow s = new AutoShow();
        s.set(true, 1000);
        AutoShow.Next nx = new AutoShow.Next() {
            @Override public int next(int page) { return Theme.nextAuto(Theme.F1, page); }
            @Override public boolean cycles(int page) { return Theme.cycles(Theme.F1, page); }
        };
        // F1은 게이지 → 추이 → 다이노 3페이지를 돈다(10초 뒤 5초마다)
        is("theme auto f1 waits at drive", Theme.PAGE_F1_DRIVE, s.tick(2000, Theme.PAGE_F1_DRIVE, -1, false, nx, Theme.PAGE_F1_DRIVE));
        is("theme auto f1 drive to trace", Theme.PAGE_F1_TRACE, s.tick(11000, Theme.PAGE_F1_DRIVE, -1, false, nx, Theme.PAGE_F1_DRIVE));
        is("theme auto f1 trace to dyno", Theme.PAGE_F1_DYNO, s.tick(16500, Theme.PAGE_F1_TRACE, -1, false, nx, Theme.PAGE_F1_DRIVE));
        is("theme auto f1 dyno to drive", Theme.PAGE_F1_DRIVE, s.tick(22000, Theme.PAGE_F1_DYNO, -1, false, nx, Theme.PAGE_F1_DRIVE));
        // 설정 페이지(신호 확인)에 있을 때 자동 순환이 켜져 있으면 게이지 화면으로 돌아간다(next.cycles=false → first)
        is("theme auto f1 from settings to first page", Theme.PAGE_F1_DRIVE, s.tick(30000, Theme.PAGE_SIG, -1, false, nx, Theme.PAGE_F1_DRIVE));
        // 순환 대상이 아닌 페이지(시계 페이지 등)에서 켜지면 테마의 첫 순환 페이지로 간다
        AutoShow sc = new AutoShow();
        sc.set(true, 1000);
        AutoShow.Next nc = new AutoShow.Next() {
            @Override public int next(int page) { return Theme.nextAuto(Theme.CLOCK, page); }
            @Override public boolean cycles(int page) { return Theme.cycles(Theme.CLOCK, page); }
        };
        is("theme auto clock from clock page to drive", Theme.PAGE_DRIVE, sc.tick(2000, Theme.PAGE_CLOCK, -1, false, nc, Theme.PAGE_DRIVE));
        is("theme auto clock next dpf", Theme.PAGE_DPF, sc.tick(7000, Theme.PAGE_DRIVE, -1, false, nc, Theme.PAGE_DRIVE));

        // State 저장/불러오기/폴백
        State st = new State();
        is("state default analyze", Theme.ANALYZE, st.theme);
        Properties p = new Properties();
        st.theme = Theme.F1;
        st.save(p);
        is("state saved theme", Theme.F1, State.load(p).theme);
        p.setProperty("theme", "clock");
        is("state loaded clock", Theme.CLOCK, State.load(p).theme);
        p.setProperty("theme", "bogus");
        is("state bogus theme falls back analyze", Theme.ANALYZE, State.load(p).theme);
        p.remove("theme");
        is("state missing theme falls back analyze", Theme.ANALYZE, State.load(p).theme);
        p.setProperty("theme", "");
        is("state empty theme falls back analyze", Theme.ANALYZE, State.load(p).theme);
    }
    /** 1.5: 실차 로그에서 나온 문제(배터리 0xFF, TPMS 0, 연료 출렁임, DPF 주기, 음수 차압, 지원 PID) 시험. */
    static void stage1() {
        is("fuel poll 1min", 60000L, Obd.get(Obd.FUEL).every);
        is("dpf fast", true, Obd.get(Obd.DPF).fast());
        is("maf fast", true, Obd.get(Obd.MAF).fast());
        is("atf slow", false, Obd.get(Obd.ATF).fast());
        is("atf poll 3s", 3000L, Obd.get(Obd.ATF).every);
        is("soot poll 60s", 60000L, Obd.get(Obd.SOOT).every);
        is("since poll 2min", 120000L, Obd.get(Obd.SINCE).every);
        is("cool poll 10s", 10000L, Obd.get(Obd.COOL).every);
        is("tpms poll 30s", 30000L, Obd.get(Obd.TPMS_REQ).every);
        // v2.8 엔진 OBD 표준 PID
        is("load fast", true, Obd.get(Obd.LOAD).fast());
        is("thr poll 30s", 30000L, Obd.get(Obd.THR).every);
        is("pedal poll 30s", 30000L, Obd.get(Obd.PEDAL).every);
        is("rail poll 15s", 15000L, Obd.get(Obd.RAIL).every);
        is("inj poll 60s", 60000L, Obd.get(Obd.INJ).every);
        is("tq poll 30s", 30000L, Obd.get(Obd.TQ).every);
        is("cat poll 60s", 60000L, Obd.get(Obd.CAT).every);
        is("egt poll 30s", 30000L, Obd.get(Obd.EGT).every);
        is("engine pids", 9, Items.BY_GROUP[5].length);
        // 신호 확인 화면 그룹: 6개, 한 그룹에 10개(2열×5줄)까지 들어가야 화면에 다 보인다
        is("groups", 6, Items.GROUPS.length);
        is("group arrays", Items.GROUPS.length, Items.BY_GROUP.length);
        for (int g = 0; g < Items.BY_GROUP.length; g++) is("group " + g + " fits", true, Items.BY_GROUP[g].length <= 10);
        is("engine group", "엔진", Items.GROUPS[5]);
        is("egr removed", false, Items.ALL.containsKey("egr") || Items.ALL.containsKey("cmd") || Items.ALL.containsKey("egerr"));
        is("no egr request", false, Obd.has(0x10069) || Obd.has(0x1002C) || Obd.has(0x1002D));

        // 빠른 순환에 MAF·DPF가 들어가고, 느린 요청(냉각수)은 빠른 순환이 끝날 때 하나씩 끼어든다.
        Set<Integer> want = new HashSet<Integer>();
        want.add(Obd.COOL);
        want.add(Obd.DPF);
        want.add(Obd.MAF);
        Poll pp = new Poll();
        Obd.Req pr = pp.next(want, 0);
        is("fast has maf", Obd.MAF, pr.key);
        pp.done(pr, Elm.OK, 100);
        is("fast has dpf", Obd.DPF, pp.next(want, 110).key);

        // 빠른 요청이 due가 아니어도 순번이 밀리지 않는다(예전에는 MAP/FLOW를 건너뛰었다).
        Set<Integer> fw = new HashSet<Integer>();
        fw.add(Obd.RPM);
        fw.add(Obd.FLOW);
        fw.add(Obd.ATF);
        Poll pf = new Poll();
        Obd.Req a = pf.next(fw, 0);
        is("fast order 1", Obd.RPM, a.key);
        pf.done(a, Elm.OK, 100);
        is("fast order 2", Obd.FLOW, pf.next(fw, 150).key);

        byte[] bm = b("BE 1F A8 13");
        is("pid 0C supported", true, Obd.supports(0, 0x0C, bm));
        is("pid 0B unsupported", false, Obd.supports(0, 0x0B, bm));
        is("pid base 42", 0x40, Obd.baseOf(0x42));
        is("pid 42 supported", true, Obd.supports(0x40, 0x42, b("FF FF FF FF")));

        long t = 1000;
        Model m = new Model();
        byte[] bat = new byte[42];
        java.util.Arrays.fill(bat, (byte) 0xFF);
        bat[9] = 55;
        bat[10] = 93;
        bat[20] = 90;
        m.frame(Obd.BAT, bat, t);
        eq("battery 0xFF voltage", Double.NaN, m.shown("bv"));
        eq("battery 0xFF current", Double.NaN, m.shown("ba"));
        eq("battery 0xFF temp", Double.NaN, m.shown("bt"));
        eq("battery soc kept", 55, m.shown("bs"));
        eq("battery soh kept", 93, m.shown("bh"));
        eq("battery capacity kept", 90, m.shown("bc"));
        m.frame(Obd.VOLT, b("36 B0"), t); // 14000 × 0.001 = 14.0 V
        near("battery 0142 fallback", 14.0, m.shown("bv"), 1e-9);

        // 표준 0133 대기압과 010B MAP로 부스트 계산, 0110 MAF
        m.frame(Obd.BARO_STD, b("64"), t); // 100 kPa = 1000 hPa
        eq("baro 0133", 1000, m.shown("baro"));
        m.frame(Obd.MAP, b("65"), t);      // 101 kPa = 1010 hPa
        near("boost 010B - 0133", .01, m.shown("boost"), 1e-9);
        m.frame(Obd.MAP, b("FF"), t);      // 255 kPa: 1바이트 상한도 진짜 값
        near("boost 010B max", 1.55, m.shown("boost"), 1e-9);
        m.frame(Obd.MAP, b("00"), t);
        eq("boost 010B zero none", Double.NaN, m.shown("boost"));
        m.frame(Obd.MAP, b("65"), t);
        m.frame(Obd.MAF, b("01 2C"), t);   // 300 × 0.01 = 3.0 g/s
        near("maf 0110", 3.0, m.shown("maf"), 1e-9);

        // format 3 저장 파일의 손대지 않은 대기압 기본 출처는 0133으로 옮기고, 고친 항목은 둔다.
        Model om = new Model();
        Properties op = roundTrip(om.save());
        op.setProperty("format", "3");
        op.setProperty("c.baro", "obd:22ED01|9|0|13.72549|0.0|1|0,7,6,5|0");
        Model or = new Model();
        or.load(op);
        is("format 6 baro default", "obd:0133", or.cfg.get("baro").src);
        Properties op2 = roundTrip(om.save());
        op2.setProperty("format", "3");
        op2.setProperty("c.baro", "obd:22ED01|9|0|14.0|0.0|1|0,7,6,5|0");
        Model or2 = new Model();
        or2.load(op2);
        is("format 4 keeps edited baro", "obd:22ED01", or2.cfg.get("baro").src);

        Model tm = new Model();
        tm.frame(Obd.TPMS_REQ, new byte[20], t);
        eq("tpms zero psi", Double.NaN, tm.shown("tp0"));
        eq("tpms zero temp", Double.NaN, tm.shown("tt0"));

        Model dm = new Model();
        byte[] dpf = new byte[40];
        dpf[20] = 78;
        dpf[31] = 22;
        dpf[32] = 100;
        dm.frame(Obd.DPF, dpf, t);
        eq("dpf negative dp clamped", 0, dm.shown("dp"));
        eq("dpf regen on", 1, dm.shown("regen"));
        dm.tick(t + 4000);
        eq("dpf regen kept 4s", 1, dm.shown("regen"));

        Model fm = new Model();
        long ft = 1000;
        fm.frame(0x8610, avn(60, true), ft);
        byte[] fu = new byte[5];
        fu[4] = 72;
        fm.frame(Obd.FUEL, fu, ft);
        eq("fuel first 36L", 36, fm.shown("left"));
        fu[4] = 40;
        fm.frame(Obd.FUEL, fu, ft + 60000);
        eq("fuel moving slew 0.5L", 35.5, fm.shown("left"));
        fm.frame(0x8610, avn(0, true), ft + 120000);
        fu[4] = 100;
        fm.frame(Obd.FUEL, fu, ft + 120000);
        eq("fuel stopped does not jump", 36, fm.shown("left"));
        long gt = ft + 120000 + 300001;
        fm.frame(Obd.FUEL, fu, gt);
        eq("fuel fresh after 5min gap", 50, fm.shown("left"));
        fm.tick(gt + 65000);
        eq("fuel kept 65s", 50, fm.shown("left"));
        fm.tick(gt + 76000);
        eq("fuel stale after 75s", Double.NaN, fm.shown("left"));

        Model dz = new Model();
        dz.frame(0x5D7, b("00 00 00 00 00 00 00 00"), 1000);
        eq("dte zero is none", Double.NaN, dz.shown("dte"));
    }

    static void v32() {
        // 22ED27 실차 원문(62 ED 27 뒤 42바이트): b32..37 = 전류(BE16 부호)/10, 전압/1000+6, 온도/2−40
        long t = 1000;
        Model m = new Model();
        byte[] start = b("C7 FF A0 F0 3B 03 FF FF FF 3E 5C B8 00 4C 1F 02 E1 00 00 20 5A 0A 00 00 FF 00 FF FF FF FF FF 00 FB 05 0F 34 00 56 FF FF FF FF");
        m.frame(Obd.BAT, start, t);
        near("v32 bat start current", -127.5, m.shown("ba"), 1e-9);
        near("v32 bat start voltage", 9.892, m.shown("bv"), 1e-9);
        near("v32 bat start temp", 3.0, m.shown("bt"), 1e-9);
        eq("v32 bat start soc", 62, m.shown("bs"));
        eq("v32 bat start soh", 92, m.shown("bh"));
        eq("v32 bat start cap", 90, m.shown("bc"));
        Model.Val sv = m.calc(Items.ALL.get("ba"), m.cfg.get("ba"));
        is("v32 negative current ok", true, sv.ok);
        eq("v32 negative current raw", -1275, sv.raw);
        eq("v32 read BE16S", -1275, Model.read(Src.BE16S, b("FB 05"), 0));

        byte[] run = b("C7 FF A0 F0 0B 00 FF FF FF 3E 5C B8 00 64 5C 03 AC 00 00 62 5A 6A 00 00 FF 00 FF FF FF FF FF 00 00 17 21 A1 00 56 FF FF FF FF");
        m.frame(Obd.BAT, run, t + 361000);
        near("v32 bat run current", 2.3, m.shown("ba"), 1e-9);
        near("v32 bat run voltage", 14.609, m.shown("bv"), 1e-9);
        near("v32 bat run temp", 3.0, m.shown("bt"), 1e-9);

        byte[] idle = b("C7 FF A0 F0 0B 03 FF FF FF 3E 5C B8 00 5F DA 03 85 00 00 00 5A 6A 00 00 FF 00 FF FF FF FF FF 00 FE FC 18 73 00 56 FF FF FF FF");
        m.frame(Obd.BAT, idle, t + 625000);
        near("v32 bat idle discharge", -26.0, m.shown("ba"), 1e-9);
        near("v32 bat idle voltage", 12.259, m.shown("bv"), 1e-9);

        byte[] warm = b("C7 FF A0 F0 0B 01 FF FF FF 37 5D BA 00 60 8D 03 8B 00 00 56 5A 2A 00 00 FF 00 FF FF FF FF FF 00 00 D2 21 36 00 67 FF FF FF FF");
        m.frame(Obd.BAT, warm, t + 1500000);
        near("v32 bat warm current", 21.0, m.shown("ba"), 1e-9);
        near("v32 bat warm voltage", 14.502, m.shown("bv"), 1e-9);
        near("v32 bat warm temp", 11.5, m.shown("bt"), 1e-9);
        eq("v32 bat warm soc", 55, m.shown("bs"));
        eq("v32 bat warm soh", 93, m.shown("bh"));

        // b6~b8이 FF인 구형 배터리센서 자리만 바꿔도 새 블록은 살아 있어야 한다(전원/온도/전류)
        Model ffb = new Model();
        byte[] bff = new byte[42];
        java.util.Arrays.fill(bff, (byte) 0xFF);
        bff[9] = 55; bff[10] = 93; bff[20] = 90;
        ffb.frame(Obd.BAT, bff, t);
        eq("v32 bat FF voltage", Double.NaN, ffb.shown("bv"));
        eq("v32 bat FF current", Double.NaN, ffb.shown("ba"));
        eq("v32 bat FF temp", Double.NaN, ffb.shown("bt"));
        eq("v32 bat FF soc kept", 55, ffb.shown("bs"));
        ffb.frame(Obd.VOLT, b("36 B0"), t);
        near("v32 bat FF 0142 fallback", 14.0, ffb.shown("bv"), 1e-9);

        // 22C00B: OBDb 2018 실차 캡처(채워진 응답) → 바퀴 순서·×0.2·−50 확인
        Model tm = new Model();
        byte[] good = b("FF FF FF 80 A6 53 04 00 A5 52 04 00 C0 54 04 00 C1 54 04 00 FB 87 AF 87 AF 92 BE 92 BE");
        tm.frame(Obd.TPMS_REQ, good, 1000);
        near("v32 tp FL psi", 33.2, tm.shown("tp0"), 1e-9);
        eq("v32 tt FL", 33, tm.shown("tt0"));
        near("v32 tp FR psi", 33.0, tm.shown("tp1"), 1e-9);
        eq("v32 tt FR", 32, tm.shown("tt1"));
        near("v32 tp RL psi", 38.6, tm.shown("tp2"), 1e-9);
        eq("v32 tt RL", 34, tm.shown("tt2"));
        near("v32 tp RR psi", 38.4, tm.shown("tp3"), 1e-9);
        eq("v32 tt RR", 34, tm.shown("tt3"));
        is("v32 tpmsAny good", true, Model.tpmsAny(good));

        // 이 차의 실제 빈 응답(네 바퀴 00 00 00 02, 꼬리 37 96 AB…). 값이 있었으면 바퀴별로 지킨다.
        byte[] empty = b("FF FF FF 80 00 00 00 02 00 00 00 02 00 00 00 02 00 00 00 02 37 96 AB 96 AB 96 AB 96 AB");
        is("v32 tpmsAny empty", false, Model.tpmsAny(empty));
        tm.frame(Obd.TPMS_REQ, empty, 31000);
        near("v32 tpms kept FL", 33.2, tm.shown("tp0"), 1e-9);
        near("v32 tpms kept RL", 38.6, tm.shown("tp2"), 1e-9);
        eq("v32 tpms kept tt RR", 34, tm.shown("tt3"));
        Model.Val tv = tm.calc(Items.ALL.get("tp0"), tm.cfg.get("tp0"));
        eq("v32 tpms frame time refreshed", 0, tv.age);

        // 일부 바퀴만 새 값이면 그 바퀴는 갱신하고 빈 바퀴는 최근 값을 지킨다.
        byte[] partial = b("FF FF FF 80 A7 54 04 00 00 00 00 02 00 00 00 02 00 00 00 02 37 96 AB 96 AB 96 AB 96 AB");
        tm.frame(Obd.TPMS_REQ, partial, 61000);
        near("v32 tpms partial updates FL", 33.4, tm.shown("tp0"), 1e-9);
        eq("v32 tpms partial updates tt FL", 34, tm.shown("tt0"));
        near("v32 tpms partial keeps RL", 38.6, tm.shown("tp2"), 1e-9);
        near("v32 tpms partial keeps RR", 38.4, tm.shown("tp3"), 1e-9);

        // 마지막 실제 값에서 10분이 넘은 뒤 빈 응답이 오면 옛 값을 되살리지 않는다.
        tm.frame(Obd.TPMS_REQ, empty, 61000 + Model.TPMS_KEEP_MS + 1);
        eq("v32 tpms old empty clears", Double.NaN, tm.shown("tp0"));
        eq("v32 tpms old empty clears RL", Double.NaN, tm.shown("tp2"));

        Model tz = new Model();
        tz.frame(Obd.TPMS_REQ, empty, 1000);
        eq("v32 tpms empty only none", Double.NaN, tz.shown("tp0"));

        // v3.4.7: 015C(00 고정·무효) 정상 모드 능동 요청 제거, 013C=01 8E는 값 없음
        Model sm = new Model();
        sm.frame(Obd.CAT, b("01 8E"), 1000);
        eq("v32 cat 018E none", Double.NaN, sm.shown("cat"));
        sm.frame(Obd.CAT, b("FF FF"), 1000);
        eq("v32 cat FFFF none", Double.NaN, sm.shown("cat"));
        sm.frame(Obd.CAT, b("0B B8"), 1000);
        near("v32 cat real", 260, sm.shown("cat"), 1e-9);

        // 진단용 원문 기록 보조: OBD 헤더 판별, TPMS 22C00B 스니퍼 재조립
        is("v32 isObdLine 7A8", true, Sniffer.isObdLine("7A8102062C00BFFFFFF"));
        is("v32 isObdLine 7CE", true, Sniffer.isObdLine("7CE 03 62 B0 02 00 00 00 00"));
        is("v32 isObdLine car can", false, Sniffer.isObdLine("545 06 41 0C 1F 40 00 00"));
        is("v32 isObdLine noise", false, Sniffer.isObdLine("NO DATA"));
        Sniffer ts = new Sniffer();
        Sniffer.Msg mm = null;
        String[] zf = {"7A8102062C00BFFFFFF", "7A82180000000020000", "7A82200020000000200", "7A8230000023796AB96", "7A824AB96AB96ABAAAA"};
        for (int i = 0; i < zf.length; i++) mm = ts.feed(zf[i], 1000 + i);
        is("v32 sniff 22C00B key", 0x22C00B, mm == null ? null : Integer.valueOf(mm.key));
        is("v32 sniff 22C00B len", 29, mm == null ? -1 : mm.d.length);
        SniffGate hg = new SniffGate();
        hg.foreign(1000);
        is("v32 gate foreign locks sniff", true, hg.sniffing());
        is("v32 gate locked no retry", false, hg.checkDue(100000));

        // format 6(v3.1)의 손대지 않은 22ED27 기본 설정은 format 7에서 새 자리로 옮긴다.
        Model v6 = new Model();
        Properties p6 = roundTrip(v6.save());
        p6.setProperty("format", "6");
        p6.setProperty("c.bv", "obd:22ED27|7|0|0.05|6.0|1|0,7,6,5|0");
        p6.setProperty("c.ba", "obd:22ED27|6|0|0.1|0.0|1|0,7,6,5|0");
        p6.setProperty("c.bt", "obd:22ED27|8|0|0.5|-40.0|1|0,7,6,5|0");
        Model up = new Model();
        up.load(p6);
        is("v32 migrate bv at", 34, up.cfg.get("bv").at);
        is("v32 migrate bv rd", Src.BE16, up.cfg.get("bv").rd);
        near("v32 migrate bv mul", .001, up.cfg.get("bv").mul, 0);
        is("v32 migrate ba at", 32, up.cfg.get("ba").at);
        is("v32 migrate ba rd", Src.BE16S, up.cfg.get("ba").rd);
        is("v32 migrate bt at", 36, up.cfg.get("bt").at);
        is("v32 migrate bt rd", Src.BE16, up.cfg.get("bt").rd);
        near("v32 migrate bt add", -40, up.cfg.get("bt").add, 0);
        is("v32 save format 7", "7", up.save().getProperty("format"));

        Properties p7 = roundTrip(v6.save());
        p7.setProperty("format", "6");
        p7.setProperty("c.bv", "obd:22ED27|7|0|0.06|6.0|1|0,7,6,5|0"); // 사용자가 곱하기를 고침
        p7.setProperty("c.ba", "obd:22ED27|6|0|0.1|0.0|1|0,7,6,5|1");   // 확인 표시
        Model keep = new Model();
        keep.load(p7);
        is("v32 keep edited bv", 7, keep.cfg.get("bv").at);
        is("v32 keep confirmed ba", 6, keep.cfg.get("ba").at);
    }

    static void v33() {
        // v3.3: 하루 한 파일 CSV 이름과 헤더 비교
        is("v33 drive name", "drive_20261229.csv", CsvName.drive("20261229", 1));
        is("v33 drive name 2", "drive_20261229_2.csv", CsvName.drive("20261229", 2));
        is("v33 sig name", "sig_20261229.csv", CsvName.sig("20261229", 1));
        is("v33 sig name 2", "sig_20261229_2.csv", CsvName.sig("20261229", 2));
        is("v33 num base", 1, CsvName.number("drive_20261229.csv", "drive_", "20261229"));
        is("v33 num 2", 2, CsvName.number("drive_20261229_2.csv", "drive_", "20261229"));
        is("v33 num other day", 0, CsvName.number("drive_20261228.csv", "drive_", "20261229"));
        is("v33 num bad suffix", 0, CsvName.number("drive_20261229_1.csv", "drive_", "20261229"));
        is("v33 num old timestamp", 0, CsvName.number("drive_20261229_123020.csv", "drive_", "20261229"));
        is("v33 num old sig timestamp", 0, CsvName.number("sig_20261229_123013.csv", "sig_", "20261229"));
        is("v33 num sig 2", 2, CsvName.number("sig_20261229_2.csv", "sig_", "20261229"));
        is("v33 header BOM CRLF", true, CsvName.headerMatches("\uFEFFa,b\r", "a,b\r\n"));
        is("v33 header diff", false, CsvName.headerMatches("a,b", "a,c"));
        is("v33 header null", false, CsvName.headerMatches(null, "a,b"));

        // v3.3: ATMA ALL로 들어오는 11비트 CAN 프레임
        Sniffer cs = new Sniffer();
        Sniffer.Msg cm = cs.feed("316051B580C00000000", 1000); // 0x316, LE 0x0C58 = 3160 -> 790 rpm
        is("v33 can 316 key", 0x316, cm == null ? null : Integer.valueOf(cm.key));
        is("v33 can 316 len", 8, cm == null ? -1 : cm.d.length);
        is("v33 can 316 not obd activity", false, cs.activity());
        is("v33 raw line can", true, Sniffer.isRawLine("316051B580C00000000"));
        is("v33 raw line obd", true, Sniffer.isRawLine("7E803410C0C52"));
        is("v33 obd line rejects can", false, Sniffer.isObdLine("316051B580C00000000"));
        is("v33 raw line noise", false, Sniffer.isRawLine("SEARCHING..."));
        is("v33 raw line 29bit", false, Sniffer.isRawLine("18DAF11003410C1F40"));
        is("v33 unknown can ignored", null, new Sniffer().feed("1000102030405060708", 1000));
        is("v33 unknown can activity false", false, new Sniffer().activity());

        Model rm = new Model();
        rm.frame(0x316, b("05 1B 58 0C 00 00 00 00"), 1000);
        near("v33 can rpm 790", 790, rm.shown("rpm"), 1e-9);
        // OBD 010C가 있으면 그쪽이 우선, 2.5초 넘게 오래되면 CAN 0x316로 대체
        rm.frame(Obd.RPM, b("0C 52"), 1000); // 788.5 rpm
        near("v33 obd rpm priority", 788.5, rm.shown("rpm"), 1e-9);
        rm.frame(0x316, b("05 1B 80 0C 00 00 00 00"), 4000); // 800 rpm
        rm.tick(4000);
        near("v33 can rpm fallback", 800, rm.shown("rpm"), 1e-9);
        rm.tick(7000);
        eq("v33 can rpm stale", Double.NaN, rm.shown("rpm"));

        Model cm2 = new Model();
        cm2.frame(0x329, b("00 6A 00 00 00 00 00 00"), 1000); // data[1]=106 -> 31.5°C
        near("v33 can coolant fallback", 31.5, cm2.shown("cool"), 1e-9);

        Model bm = new Model();
        bm.frame(0x492, b("00 00 80 3E 96 00 00 00"), 1000); // boost raw 1000, oil raw 150
        near("v33 can boost fallback", .309, bm.shown("boost"), 1e-9);
        near("v33 can oil fallback", 72.5, bm.shown("oil"), 1e-9);
    }

    static void v34() {
        // v3.4(B안): 시동 ON + OBD 미연결이 60초 이어지면 종료. 연결되면 리셋, 끊기면 다시 60초.
        ExitWatch w = new ExitWatch();
        is("v34 no exit at 59s", false, w.due(IgnWatch.ON, false, 1000));
        is("v34 59.999s no exit", false, w.due(IgnWatch.ON, false, 60999));
        is("v34 exit at 60s +", true, w.due(IgnWatch.ON, false, 61000));
        is("v34 connected resets", false, w.due(IgnWatch.ON, true, 70000));
        is("v34 disconnect starts new wait", false, w.due(IgnWatch.ON, false, 80000));
        is("v34 59.9s after disconnect", false, w.due(IgnWatch.ON, false, 139999));
        is("v34 60s after disconnect", true, w.due(IgnWatch.ON, false, 140000));

        ExitWatch w2 = new ExitWatch();
        is("v34 w2 first missing", false, w2.due(IgnWatch.ON, false, 0));
        is("v34 reconnect at 59s", false, w2.due(IgnWatch.ON, true, 59000));
        is("v34 drop after reconnect", false, w2.due(IgnWatch.ON, false, 60000));
        is("v34 59.9s after drop", false, w2.due(IgnWatch.ON, false, 119999));
        is("v34 60s after drop", true, w2.due(IgnWatch.ON, false, 120000));

        ExitWatch w3 = new ExitWatch();
        w3.due(IgnWatch.ON, false, 1000);
        is("v34 ignition off cancels", false, w3.due(IgnWatch.OFF, false, 61000));
        is("v34 ignition on new wait", false, w3.due(IgnWatch.ON, false, 62000));
        is("v34 ignition on 59.9s", false, w3.due(IgnWatch.ON, false, 121999));
        is("v34 ignition on 60s", true, w3.due(IgnWatch.ON, false, 122000));

        ExitWatch w4 = new ExitWatch();
        is("v34 unknown no exit", false, w4.due(IgnWatch.UNKNOWN, false, 1000));
        is("v34 unknown later no exit", false, w4.due(IgnWatch.UNKNOWN, false, 100000));

        ExitWatch w5 = new ExitWatch();
        is("v34 connected long no exit", false, w5.due(IgnWatch.ON, true, 1000000));
        is("v34 connected then drop", false, w5.due(IgnWatch.ON, false, 1100000));
        is("v34 connected then drop 60s", true, w5.due(IgnWatch.ON, false, 1160000));
    }

    /** v3.4.1: 2201A0 TCM d[4:6] RPM 대체, 22ED29 DPF 황, 22B002 계기전압·주행거리 대체, 22ED05 크랭크 토크. */
    static void v341() {
        Model m = new Model();
        byte[] atf = new byte[24];
        atf[4] = 0x0C;
        atf[5] = (byte) 0xD0; // 0x0CD0 = 3280 -> 820 rpm
        m.frame(Obd.ATF, atf, 1000);
        eq("v341 rpm from 2201A0", 820, m.shown("rpm"));
        m.frame(Obd.RPM, b("1F 40"), 1000); // 010C = 2000 rpm
        eq("v341 rpm 010C preferred", 2000, m.shown("rpm"));
        Model z = new Model();
        z.frame(Obd.ATF, new byte[24], 1000); // d[4:6]=0000 is no RPM
        eq("v341 rpm 2201A0 zero none", Double.NaN, z.shown("rpm"));

        byte[] sulf = new byte[12];
        sulf[0] = 0x07;
        sulf[1] = (byte) 0xD5; // 0x07D5 = 2005 -> 305.94295 mg
        m.frame(Obd.SULFUR, sulf, 1000);
        near("v341 sulfur 07D5", 0x07D5 * .15259, m.shown("sulfur"), 1e-4);

        byte[] fuel = new byte[12];
        fuel[4] = 0x75; // 58.5 L
        fuel[5] = (byte) 181; // 181 / 12.8 = 14.140625 V
        fuel[6] = 0x03;
        fuel[7] = 0x40;
        fuel[8] = 0x65; // 213093 km
        Model v = new Model();
        v.frame(Obd.FUEL, fuel, 1000);
        near("v341 fuel left", 58.5, v.shown("left"), 1e-6);
        near("v341 cluster voltage fallback", 181 / 12.8, v.shown("bv"), 1e-3);
        near("v341 odometer fallback", 213093, v.shown("odo"), 1e-6);

        byte[] crank = new byte[33];
        crank[30] = 54; // 54 * 600/255 = 127.059 Nm
        Model c = new Model();
        c.frame(Obd.CRANK, crank, 1000);
        near("v341 crank torque 54", 54 * 600.0 / 255, c.shown("ctq"), 1e-6);
        crank[30] = 7;
        c.frame(Obd.CRANK, crank, 2000);
        near("v341 crank torque 7", 7 * 600.0 / 255, c.shown("ctq"), 1e-6);
    }

    /** v3.4.2: 촉매 온도 대체 — 22ED03 d[37]/d[38] ×4.7098+99 °C. */
    static void v342() {
        byte[] since = new byte[64];
        since[37] = 2; // bix296 → 108.4196 °C
        since[38] = 6; // bix304 → 127.2588 °C
        Model m = new Model();
        m.frame(Obd.SINCE, since, 1000);
        near("v342 cat from 22ED03 d37", 2 * 4.7098 + 99, m.shown("cat"), 1e-6);
        m.frame(Obd.CAT, b("01 8E"), 1000); // invalid 013C → alternate
        near("v342 cat 013C invalid fallback", 2 * 4.7098 + 99, m.shown("cat"), 1e-6);
        m.frame(Obd.CAT, b("0B B8"), 1000); // valid 013C → primary kept
        near("v342 cat 013C preferred", 260, m.shown("cat"), 1e-9);

        Item cat = Items.ALL.get("cat");
        Src d38 = null;
        for (Src s : cat.src) if (s.can == Obd.SINCE && s.at == 38) d38 = s;
        is("v342 cat has 22ED03 d37", true, cat.find("obd:22ED03") != null);
        is("v342 cat has 22ED03 d38", true, d38 != null);
        if (d38 != null) {
            Cfg c38 = Cfg.fromSrc(cat, d38);
            near("v342 cat d38 value", 6 * 4.7098 + 99, m.shown(cat, c38), 1e-6);
        }
    }

    /** v3.4.4: 22ED01/22E0F1 냉각수·MAP(부스트)·페달, 22ED03 EGT. (22E001 oil은 v3.4.7에서 제거) */
    static void v344() {
        byte[] ed01 = new byte[34];
        ed01[9] = 74;    // baro = 74 × 13.72549 = 1015.686 hPa
        ed01[11] = 116;  // cool = 116 × .784314 − 50 = 40.98 °C
        ed01[14] = 37;   // pedal = 37 × 100/255 = 14.51 %
        ed01[25] = 84;   // MAP = 84 × 13.72549 = 1152.94 hPa
        Model m = new Model();
        m.frame(Obd.BARO, ed01, 1000);
        near("v344 cool 22ED01 d11", 116 * .784314 - 50, m.shown("cool"), 1e-4);
        near("v344 boost 22ED01 d25", (84 * 13.72549 - 74 * 13.72549) / 1000, m.shown("boost"), 1e-5);
        near("v344 pedal 22ED01 d14", 37 * 100.0 / 255, m.shown("pedal"), 1e-5);

        byte[] dpf = new byte[40];
        dpf[8] = 116; // cool 대체 22E0F1 d8
        m.frame(Obd.DPF, dpf, 1000);
        byte[] since = new byte[64];
        since[38] = 2; // EGT = 2 × 4.7098 + 99 = 108.4196
        m.frame(Obd.SINCE, since, 1000);
        near("v344 egt 22ED03 d38", 2 * 4.7098 + 99, m.shown("egt"), 1e-6);

        m.frame(Obd.COOL, b("5B"), 1000);
        eq("v344 cool 0105 preferred", 51, m.shown("cool"));
        m.frame(Obd.PEDAL, b("25"), 1000);
        near("v344 pedal 0149 preferred", 37 * 100.0 / 255, m.shown("pedal"), 1e-4);
    }

    /** v3.4.5: 22ED01 d5/d7/d18/d19와 22ED94 d4/d5/d6 대체 출처, 회전수 곱셈. */
    static void v345() {
        byte[] e = new byte[34];
        e[5] = 29;    // rail = 29 × 10.1 = 292.9 bar
        e[7] = 81;    // maf = 81 × 1068 ÷ 5067
        e[9] = 74;    // baro
        e[18] = 34;   // flow = 34 × 1068 × 5.3537e-5
        e[19] = (byte) 179; // v3.4.6: bv 대체로 쓰지 않음
        Model r = new Model();
        r.frame(Obd.RPM, b("10 B0"), 1000); // 1068 rpm (BE16 4272 ÷ 4)
        r.frame(Obd.BARO, e, 1000);
        near("v345 rail 22ED01 d5", 29 * 10.1, r.shown("rail"), 1e-6);
        near("v345 maf 22ED01 d7", 81 * 1068.0 / 5067, r.shown("maf"), 1e-6);
        near("v345 flow 22ED01 d18", 34 * 1068.0 * 5.3537e-5, r.shown("flow"), 1e-9);

        Model p = new Model();
        p.frame(Obd.RAIL, b("0B 54"), 1000); // 2900 × 0.1 = 290 bar
        near("v345 rail 0159 preferred", 290, p.shown("rail"), 1e-9);
        p.frame(Obd.MAF, b("0B B8"), 1000);
        near("v345 maf 0110 preferred", 30, p.shown("maf"), 1e-9);
        p.frame(Obd.FLOW, b("00 78"), 1000);
        near("v345 flow 015E preferred", 6, p.shown("flow"), 1e-9);

        Model q = new Model();
        byte[] d = new byte[8];
        d[4] = 56; // cool = 56 × 0.784314 − 0.5882
        d[5] = 23; // cat = 23 × 4.7098 + 0.0942
        d[6] = 25; // egt = 25 × 4.7098 + 0.0942
        q.frame(Obd.SOOT, d, 1000);
        near("v345 cool 22ED94 d4", 56 * .784314 - .5882, q.shown("cool"), 1e-6);
        near("v345 cat 22ED94 d5", 23 * 4.7098 + .0942, q.shown("cat"), 1e-6);
        near("v345 egt 22ED94 d6", 25 * 4.7098 + .0942, q.shown("egt"), 1e-6);

        Model miss = new Model();
        miss.frame(Obd.BARO, e, 1000);
        eq("v345 maf needs rpm", Double.NaN, miss.shown("maf"));
        eq("v345 flow needs rpm", Double.NaN, miss.shown("flow"));

        // rpm이 2201A0 대체여도 곱셈 인자로 동작한다
        Model a = new Model();
        byte[] atf = new byte[39];
        atf[4] = 0x10; atf[5] = (byte) 0xB0; // 2201A0 d4:6 ÷4 = 1068 rpm
        a.frame(Obd.ATF, atf, 1000);
        a.frame(Obd.BARO, e, 1000);
        near("v345 maf uses 2201A0 rpm", 81 * 1068.0 / 5067, a.shown("maf"), 1e-6);

        // 22ED01 d18 대체 flow가 총소모량 적산에도 들어간다
        Model f = new Model();
        long t = 1000;
        for (int i = 0; i < 600; i++) {
            t += 100;
            f.frame(Obd.RPM, b("10 B0"), t);
            f.frame(0x8610, avn(60, true), t);
            f.frame(Obd.BARO, e, t);
            f.tick(t);
        }
        double want = 34 * 1068.0 * 5.3537e-5;
        near("v345 flow fallback fresh", want, f.shown("flow"), 1e-9);
        near("v345 used integrates fallback flow", want * 60 / 3600, f.shown("used"), 1e-4);
    }

    /** v3.4.6 검토 반영: 22ED01 d[19]는 bv 대체에서 제외(참고용). */
    /** v3.5.3: 연료 온도 [추정] — 22ED01 d[27] × 0.784314 − 50 °C, 추가 OBD 요청 없음. */
    static void v353() {
        Item f = Items.ALL.get("fuel");
        is("v353 fuel exists", true, f != null);
        is("v353 fuel source", "obd:22ED01", f.src[0].key);
        is("v353 battery group 10", 10, Items.BY_GROUP[4].length);
        Model m = new Model();
        byte[] e = new byte[34];
        e[27] = 100;
        m.frame(Obd.BARO, e, 1000);
        near("v353 fuel d27", 100 * .784314 - 50, m.shown("fuel"), 1e-6);
    }

    static void v346() {
        is("v346 bv has no 22ED01 source", null, Items.ALL.get("bv").find("obd:22ED01"));
        Model m = new Model();
        byte[] e = new byte[34];
        e[19] = (byte) 179;
        m.frame(Obd.BARO, e, 1000);
        eq("v346 bv ignores d19 only", Double.NaN, m.shown("bv"));
    }

    /** v3.4.7: turbo 삭제, 엔진 오일 정상/sniff 공통(0x492만), 015C·22E001·0174 요청 제거. */
    static void v347() {
        is("items 53 (v3.5.3 fuel added)", 53, Items.ALL.size());
        is("v347 no turbo item", false, Items.ALL.containsKey("turbo"));
        is("v347 engine group 9", 9, Items.BY_GROUP[5].length);
        is("v347 no 0174 request", false, Obd.has(0x10000 | 0x74));
        is("v347 no 015C request", false, Obd.has(0x10000 | 0x5C));
        is("v347 no 22E001 request", false, Obd.has(0x220000 | 0xE001));
        Item oil = Items.ALL.get("oil");
        is("v347 oil source count 1", 1, oil.src.length);
        is("v347 oil only 0x492", "0x492", oil.src[0].key);
        Model m = new Model();
        m.frame(0x492, b("00 00 80 3E 96 00 00 00"), 1000);
        near("v347 oil 0x492 d4", 150 * .75 - 40, m.shown("oil"), 1e-9);
        m.frame(0x492, b("00 00 80 3E 00 00 00 00"), 2000);
        eq("v347 oil 0x492 00 none", Double.NaN, m.shown("oil"));
    }

    /** v3.4.9: 12-30 오후 로그에서 찾은 연료 잔량 고주파 출렁임(시간 기준 0.5 L/분 제한)과 SniffRetry 60초 재시도. */
    static void v349() {
        Model f = new Model();
        byte[] fu = new byte[5]; fu[4] = 110; // 55.0 L
        f.frame(Obd.FUEL, fu, 1000);
        eq("v349 fuel base", 55, f.shown("left"));
        long t = 1000;
        for (int i = 0; i < 20; i++) {
            t += 500;
            fu[4] = (byte) (i % 2 == 0 ? 118 : 102); // 59 L ↔ 51 L 출렁임
            f.frame(Obd.FUEL, fu, t);
        }
        double v = f.shown("left");
        is("v349 fuel high-rate jitter bounded", true, Math.abs(v - 55) <= 0.09 + 1e-9);
        Model g = new Model();
        byte[] a = new byte[5]; a[4] = 110;
        byte[] b = new byte[5]; b[4] = 120; // +5 L, 0.5초 뒤
        g.frame(Obd.FUEL, a, 1000);
        g.frame(Obd.FUEL, b, 1500);
        near("v349 fuel 0.5s step limited", 55 + (500 / 60000.0) * 0.5, g.shown("left"), 1e-6);
        Model p = new Model();
        p.frame(Obd.FUEL, a, 1000);
        p.frame(Obd.FUEL, b, 61000);
        eq("v349 fuel 60s step keeps 0.5L", 55.5, p.shown("left"));

        SniffRetry r = new SniffRetry();
        long rt = 1000;
        int act = 0;
        for (int i = 0; i < 6; i++) {
            while (!r.ready(rt)) rt += 10;
            r.started(rt, r.narrow() ? "7E8" : "7EX");
            rt += 500;
            act = r.drop(rt);
        }
        is("v349 retry sixth stops", SniffRetry.STOP, act);
        is("v349 retry waits 60s", false, r.ready(rt + SniffRetry.STOP_WAIT_MS - 1));
        is("v349 retry ready after 60s", true, r.ready(rt + SniffRetry.STOP_WAIT_MS));
        is("v349 retry widens next cycle", false, r.narrow());
    }

    // ---- HW301 경로 안내 HUD (UDP 38888 "STG1" + iAP2 Route Guidance) ----
    static byte[] hudTlv(int id, byte[] v) {
        byte[] p = new byte[4 + v.length];
        int n = v.length + 4;
        p[0] = (byte) (n >> 8); p[1] = (byte) n;
        p[2] = (byte) (id >> 8); p[3] = (byte) id;
        System.arraycopy(v, 0, p, 4, v.length);
        return p;
    }

    static byte[] hudNum(long v) {
        byte[] r = new byte[8];
        for (int i = 7; i >= 0; i--) {
            r[i] = (byte) v;
            v >>= 8;
        }
        int i = 0;
        while (i < 7 && r[i] == 0) i++;
        byte[] o = new byte[8 - i];
        System.arraycopy(r, i, o, 0, o.length);
        return o;
    }

    static byte[] hudStr(String s) throws Exception {
        return s.getBytes("UTF-8");
    }

    static byte[] hudList(int... ids) {
        byte[] r = new byte[ids.length * 2];
        for (int i = 0; i < ids.length; i++) {
            r[2 * i] = (byte) (ids[i] >> 8);
            r[2 * i + 1] = (byte) ids[i];
        }
        return r;
    }

    static byte[] hudMsg(int id, byte[]... params) {
        int n = 6;
        for (byte[] p : params) n += p.length;
        byte[] m = new byte[n];
        m[0] = m[1] = 0x40;
        m[2] = (byte) (n >> 8); m[3] = (byte) n;
        m[4] = (byte) (id >> 8); m[5] = (byte) id;
        int o = 6;
        for (byte[] p : params) {
            System.arraycopy(p, 0, m, o, p.length);
            o += p.length;
        }
        return m;
    }

    static byte[] hudPkt(int id, byte[] msg) {
        byte[] r = new byte[8 + msg.length];
        r[0] = 'S'; r[1] = 'T'; r[2] = 'G'; r[3] = '1';
        r[4] = (byte) (id >> 8); r[5] = (byte) id;
        int n = msg.length;
        r[6] = (byte) (n >> 8); r[7] = (byte) n;
        System.arraycopy(msg, 0, r, 8, msg.length);
        return r;
    }

    static void hud() throws Exception {
        Hud h = new Hud();
        long t = 5000;
        Hud.Snap s = h.snap(t);
        is("hud initially hidden", false, s.active);

        byte[] pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x0000, hudNum(0x10)),
            hudTlv(0x0001, hudNum(1)),
            hudTlv(0x0003, hudStr("테헤란로")),
            hudTlv(0x0004, hudStr("강남역")),
            hudTlv(0x000A, hudNum(300)),
            hudTlv(0x000B, hudStr("300m")),
            hudTlv(0x000C, hudNum(Hud.UNIT_METERS)),
            hudTlv(0x000D, hudList(1, 2)),
            hudTlv(0x000E, hudNum(2)),
            hudTlv(0x0013, hudStr("NAVER")),
            hudTlv(0x0014, hudNum(1))));
        is("hud update accepted", true, h.feed(pkt, 0, pkt.length, t));
        s = h.snap(t);
        is("hud active", true, s.active);
        is("hud route state", 1, s.routeState);
        is("hud distance string", "300m", s.distance);
        is("hud road falls back to current", "테헤란로", s.road);
        is("hud no next road yet", false, s.nextRoad);
        is("hud maneuver unknown until 5202", Hud.TYPE_NOT_SET, s.type);

        pkt = hudPkt(Hud.MSG_MANEUVER, hudMsg(Hud.MSG_MANEUVER,
            hudTlv(0x0001, hudNum(1)),
            hudTlv(0x0002, hudStr("좌회전")),
            hudTlv(0x0003, hudNum(1)),
            hudTlv(0x0004, hudStr("올림픽대로")),
            hudTlv(0x0005, hudNum(120))));
        is("hud maneuver accepted", true, h.feed(pkt, 0, pkt.length, t + 100));
        s = h.snap(t + 100);
        is("hud active maneuver type left", 1, s.type);
        is("hud next road", "올림픽대로", s.road);
        is("hud next road flag", true, s.nextRoad);
        is("hud desc", "좌회전", s.desc);
        is("hud current road kept", "테헤란로", s.currentRoad);

        pkt = hudPkt(Hud.MSG_MANEUVER, hudMsg(Hud.MSG_MANEUVER,
            hudTlv(0x0001, hudNum(2)), hudTlv(0x0003, hudNum(2)), hudTlv(0x0004, hudStr("다른도로"))));
        is("hud other maneuver accepted", true, h.feed(pkt, 0, pkt.length, t + 200));
        s = h.snap(t + 200);
        is("hud active stays index 1", 1, s.type);
        is("hud active road stays", "올림픽대로", s.road);

        pkt = hudPkt(Hud.MSG_MANEUVER, hudMsg(Hud.MSG_MANEUVER,
            hudTlv(0x0001, hudNum(1)), hudTlv(0x0003, hudNum(2))));
        is("hud delta accepted", true, h.feed(pkt, 0, pkt.length, t + 300));
        s = h.snap(t + 300);
        is("hud delta type right", 2, s.type);
        is("hud delta keeps desc", "좌회전", s.desc);
        is("hud delta keeps after road", "올림픽대로", s.road);

        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000D, hudList(2))));
        is("hud list delta accepted", true, h.feed(pkt, 0, pkt.length, t + 400));
        s = h.snap(t + 400);
        is("hud list selects maneuver 2", 2, s.type);
        is("hud list selects maneuver 2 road", "다른도로", s.road);

        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000B, hudStr("120m"))));
        is("hud dist delta accepted", true, h.feed(pkt, 0, pkt.length, t + 500));
        is("hud dist delta", "120m", h.snap(t + 500).distance);

        // 깨진 패킷은 상태를 바꾸지 않는다
        byte[] good = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x0003, hudStr("나쁜길"))));
        byte[] bad = good.clone();
        bad[3] = '0';
        is("hud bad magic rejected", false, h.feed(bad, 0, bad.length, t + 600));
        bad = good.clone();
        bad[7]--;
        is("hud datagram length mismatch rejected", false, h.feed(bad, 0, bad.length, t + 600));
        bad = good.clone();
        bad[8] = 0x41;
        is("hud bad iap2 sync rejected", false, h.feed(bad, 0, bad.length, t + 600));
        bad = good.clone();
        bad[13] = (byte) 0x99;
        is("hud iap2 id mismatch rejected", false, h.feed(bad, 0, bad.length, t + 600));
        byte[] badMsg = hudMsg(Hud.MSG_UPDATE, hudTlv(0x0003, hudStr("나쁜길")));
        badMsg[6] = 0; badMsg[7] = 3;
        pkt = hudPkt(Hud.MSG_UPDATE, badMsg);
        is("hud tlv len<4 rejected", false, h.feed(pkt, 0, pkt.length, t + 600));
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000A, new byte[9])));
        is("hud numeric >8 bytes rejected", false, h.feed(pkt, 0, pkt.length, t + 600));
        s = h.snap(t + 600);
        is("hud rejected packets leave distance", "120m", s.distance);
        is("hud rejected packets leave road", "다른도로", s.road);

        // 숫자 거리만 있을 때 단위별 표시
        Hud f = new Hud();
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x0001, hudNum(1)),
            hudTlv(0x000A, hudNum(150)), hudTlv(0x000C, hudNum(Hud.UNIT_METERS))));
        is("hud numeric dist accepted", true, f.feed(pkt, 0, pkt.length, 1000));
        is("hud meters format", "150m", f.snap(1000).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000A, hudNum(1500))));
        is("hud numeric dist delta", true, f.feed(pkt, 0, pkt.length, 1100));
        is("hud km from meters", "1.5km", f.snap(1100).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x000C, hudNum(Hud.UNIT_KM)), hudTlv(0x000A, hudNum(12))));
        is("hud km unit accepted", true, f.feed(pkt, 0, pkt.length, 1200));
        is("hud km format", "12km", f.snap(1200).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x000C, hudNum(Hud.UNIT_FEET)), hudTlv(0x000A, hudNum(600))));
        is("hud feet accepted", true, f.feed(pkt, 0, pkt.length, 1300));
        is("hud feet format", "600ft", f.snap(1300).distance);

        // 거리 문자열이 단위 없이 숫자만 와도 단위 TLV로 단위를 붙인다 ("7" + km -> "7km")
        Hud g = new Hud();
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x0001, hudNum(1)),
            hudTlv(0x000B, hudStr("7")), hudTlv(0x000C, hudNum(Hud.UNIT_KM))));
        is("hud bare dist km accepted", true, g.feed(pkt, 0, pkt.length, 1400));
        is("hud bare dist km suffix", "7km", g.snap(1400).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x000B, hudStr("300")), hudTlv(0x000C, hudNum(Hud.UNIT_METERS))));
        is("hud bare dist m accepted", true, g.feed(pkt, 0, pkt.length, 1500));
        is("hud bare dist m suffix", "300m", g.snap(1500).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000B, hudStr("1.5")),
            hudTlv(0x000C, hudNum(Hud.UNIT_YARDS))));
        is("hud bare dist yd accepted", true, g.feed(pkt, 0, pkt.length, 1600));
        is("hud bare dist yd suffix", "1.5yd", g.snap(1600).distance);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x000B, hudStr("7km")),
            hudTlv(0x000C, hudNum(Hud.UNIT_KM))));
        is("hud unit string accepted", true, g.feed(pkt, 0, pkt.length, 1700));
        is("hud unit string not doubled", "7km", g.snap(1700).distance);

        // 경로 종료(state 0)와 새 경로
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(0x0001, hudNum(0))));
        is("hud stop state accepted", true, h.feed(pkt, 0, pkt.length, t + 700));
        s = h.snap(t + 700);
        is("hud state 0 hidden", false, s.active);
        is("hud state 0 clears distance", "", s.distance);
        is("hud state 0 clears road", "", s.road);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x0001, hudNum(1)), hudTlv(0x000D, hudList(2))));
        is("hud new route accepted", true, h.feed(pkt, 0, pkt.length, t + 800));
        s = h.snap(t + 800);
        is("hud new route active", true, s.active);
        is("hud new route forgets old maneuver", Hud.TYPE_NOT_SET, s.type);
        is("hud new route no old road", "", s.road);

        // 안내 제공자가 바뀌면 회전 캐시를 버린다
        pkt = hudPkt(Hud.MSG_MANEUVER, hudMsg(Hud.MSG_MANEUVER,
            hudTlv(0x0001, hudNum(2)), hudTlv(0x0003, hudNum(3))));
        is("hud new maneuver accepted", true, h.feed(pkt, 0, pkt.length, t + 900));
        is("hud new maneuver type", 3, h.snap(t + 900).type);
        pkt = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE,
            hudTlv(0x0013, hudStr("Apple Maps")), hudTlv(0x0003, hudStr("새도로"))));
        is("hud source switch accepted", true, h.feed(pkt, 0, pkt.length, t + 1000));
        s = h.snap(t + 1000);
        is("hud source switch clears maneuver", Hud.TYPE_NOT_SET, s.type);
        is("hud source switch road", "새도로", s.road);

        is("hud fresh just inside timeout", true, h.snap(t + 1000 + Hud.STALE_MS).active);
        is("hud stale after timeout", false, h.snap(t + 1000 + Hud.STALE_MS + 1).active);
        pkt = hudPkt(Hud.MSG_LANE, hudMsg(Hud.MSG_LANE, hudTlv(0x0001, hudNum(7))));
        is("hud lane accepted", true, h.feed(pkt, 0, pkt.length, t + 2000));
        is("hud lane refreshes while active", true, h.snap(t + 2000).active);
        pkt = hudPkt(Hud.MSG_STOP, hudMsg(Hud.MSG_STOP));
        is("hud 5203 accepted", true, h.feed(pkt, 0, pkt.length, t + 2100));
        is("hud 5203 hides", false, h.snap(t + 2100).active);
        pkt = hudPkt(0x5299, hudMsg(0x5299));
        is("hud unknown message rejected", false, h.feed(pkt, 0, pkt.length, t + 2200));

        Properties p = new Properties();
        State st = new State();
        st.hudNaviX = 120; st.hudNaviY = 70; st.hudCpX = 130; st.hudCpY = 10;
        st.save(p);
        State r = State.load(p);
        is("state saved hud window", "120|70|130|10", p.getProperty("hudwin"));
        eq("hud window reload x", 120, r.hudNaviX);
        eq("hud window reload y", 70, r.hudNaviY);
        eq("hud window reload cp x", 130, r.hudCpX);
        eq("hud window reload cp y", 10, r.hudCpY);
        p.remove("hudwin");
        eq("hud window default", 16, State.load(p).hudCpX);
    }

    // ---- HW301 CarPlay 노래 정보 (iAP2 NowPlayingUpdate 0x5001) ----
    static byte[] hudCat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] r = new byte[n];
        int o = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, r, o, p.length);
            o += p.length;
        }
        return r;
    }

    static byte[] hudBe32(long v) {
        return new byte[]{(byte) (v >> 24), (byte) (v >> 16), (byte) (v >> 8), (byte) v};
    }

    static byte[] hudBe1(int v) {
        return new byte[]{(byte) v};
    }

    static byte[] npPkt(byte[]... groups) {
        return hudPkt(NowPlaying.MSG_UPDATE, hudMsg(NowPlaying.MSG_UPDATE, groups));
    }

    static void nowPlaying() throws Exception {
        NowPlaying n = new NowPlaying();
        long t = 1000;
        is("np initially hidden", false, n.snap(t).active);

        byte[] g0 = hudCat(hudTlv(1, hudStr("Hype Boy")), hudTlv(4, hudBe32(180000)),
            hudTlv(6, hudStr("NewJeans 1st EP")), hudTlv(12, hudStr("NewJeans")));
        byte[] g1 = hudCat(hudTlv(0, hudBe1(1)), hudTlv(1, hudBe32(5000)),
            hudTlv(2, hudBe32(0)), hudTlv(3, hudBe32(10)), hudTlv(7, hudStr("Melon")));
        byte[] pkt = npPkt(hudTlv(0, g0), hudTlv(1, g1));
        is("np update accepted", true, n.feed(pkt, 0, pkt.length, t));
        NowPlaying.Snap s = n.snap(t);
        is("np active", true, s.active);
        is("np playing", true, s.playing);
        is("np status", NowPlaying.STATUS_PLAYING, s.status);
        is("np title", "Hype Boy", s.title);
        is("np artist", "NewJeans", s.artist);
        is("np album", "NewJeans 1st EP", s.album);
        is("np app", "Melon", s.app);
        eq("np duration", 180000L, s.duration);
        eq("np elapsed", 5000L, s.elapsed);
        eq("np elapsed advances while playing", 6500L, s.elapsedAt(t + 1500));
        eq("np elapsed clamps at duration", 180000L, s.elapsedAt(t + 999999));
        eq("np elapsed at same time", 5000L, s.elapsedAt(t));

        // 바뀐 항목만 오는 델타: 가수만 바꾸면 제목·앨범·경과는 유지
        pkt = npPkt(hudTlv(0, hudCat(hudTlv(12, hudStr("뉴진스")))));
        is("np delta accepted", true, n.feed(pkt, 0, pkt.length, t + 100));
        s = n.snap(t + 100);
        is("np delta title kept", "Hype Boy", s.title);
        is("np delta artist", "뉴진스", s.artist);
        is("np delta album kept", "NewJeans 1st EP", s.album);
        eq("np delta elapsed base kept", 5000L, s.elapsed);
        eq("np delta elapsed from new update", 5500L, s.elapsedAt(t + 600));

        // 일시정지: 경과 시간이 멈추고 창은 남는다
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(0, hudBe1(2)))));
        is("np pause accepted", true, n.feed(pkt, 0, pkt.length, t + 200));
        s = n.snap(t + 5000);
        is("np paused active", true, s.active);
        is("np paused not playing", false, s.playing);
        is("np paused status", NowPlaying.STATUS_PAUSED, s.status);
        eq("np paused elapsed frozen", 5000L, s.elapsedAt(t + 5000));
        is("np paused fresh after playing limit", true, n.snap(t + 200 + NowPlaying.STALE_PLAYING_MS + 1000).active);

        // 빈 제목은 항목을 지우고 창을 숨긴다
        pkt = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("")))));
        is("np empty title accepted", true, n.feed(pkt, 0, pkt.length, t + 600));
        s = n.snap(t + 600);
        is("np empty title hides", false, s.active);
        is("np empty title clears artist", "", s.artist);
        is("np empty title clears album", "", s.album);
        eq("np empty title clears elapsed", -1L, s.elapsed);
        eq("np empty title clears duration", -1L, s.duration);

        // 새 곡: 제목이 바뀌면 경과·길이를 새로 시작(같은 패킷에 없으면 경과 0, 길이 없음)
        byte[] songA = npPkt(
            hudTlv(0, hudCat(hudTlv(1, hudStr("Song A")), hudTlv(4, hudBe32(200000)))),
            hudTlv(1, hudCat(hudTlv(1, hudBe32(1000)), hudTlv(0, hudBe1(1)))));
        is("np song a accepted", true, n.feed(songA, 0, songA.length, t + 700));
        s = n.snap(t + 700);
        is("np new song a active", true, s.active);
        eq("np new song a duration", 200000L, s.duration);
        eq("np new song a elapsed", 1000L, s.elapsed);
        pkt = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("Song B")))));
        is("np song b accepted", true, n.feed(pkt, 0, pkt.length, t + 800));
        s = n.snap(t + 900);
        is("np song b active", true, s.active);
        is("np song b title", "Song B", s.title);
        eq("np song b elapsed restarts", 0L, s.elapsed);
        eq("np song b duration unknown", -1L, s.duration);
        eq("np song b elapsed advances from restart", 500L, s.elapsedAt(t + 1300));

        // 정지 상태는 창을 숨긴다
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(0, hudBe1(0)))));
        is("np stopped accepted", true, n.feed(pkt, 0, pkt.length, t + 900));
        s = n.snap(t + 900);
        is("np stopped hides", false, s.active);
        is("np stopped title kept", "Song B", s.title);
        is("np stopped not playing", false, s.playing);

        // 깨진 패킷은 상태를 바꾸지 않는다
        byte[] good = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("Good")))));
        byte[] bad = good.clone();
        bad[3] = '0';
        is("np bad magic rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = good.clone();
        bad[7]--;
        is("np datagram length mismatch rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = good.clone();
        bad[8] = 0x41;
        is("np bad iap2 sync rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = good.clone();
        bad[13] = (byte) 0x52;
        is("np iap2 id mismatch rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("X")))), hudTlv(0, hudCat(hudTlv(1, hudStr("Y")))));
        is("np duplicate group rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = npPkt(hudTlv(0, hudCat(hudTlv(4, new byte[]{0, 1, 2}))));
        is("np duration not 4 bytes rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = npPkt(hudTlv(1, hudCat(hudTlv(0, hudBe1(5)))));
        is("np bad status rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        byte[] badGroup = hudCat(hudTlv(1, hudStr("X")));
        badGroup[1] = 3;
        bad = npPkt(hudTlv(0, badGroup));
        is("np bad nested tlv rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = hudPkt(Hud.MSG_UPDATE, hudMsg(Hud.MSG_UPDATE, hudTlv(1, hudNum(1))));
        is("np route update id rejected", false, n.feed(bad, 0, bad.length, t + 1000));
        bad = good.clone();
        bad[1] = 'X';
        is("np corrupted magic leaves state", false, n.feed(bad, 0, bad.length, t + 1000));
        s = n.snap(t + 1000);
        is("np rejected packets keep state", false, s.active);
        is("np rejected packets keep title", "Song B", s.title);

        // 재생 중 오래 끊기면 숨김, 일시정지 중에는 더 오래 유지
        long pt = 10000;
        pkt = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("Live")))), hudTlv(1, hudCat(hudTlv(0, hudBe1(1)))));
        is("np live accepted", true, n.feed(pkt, 0, pkt.length, pt));
        is("np playing fresh at limit", true, n.snap(pt + NowPlaying.STALE_PLAYING_MS).active);
        is("np playing stale after limit", false, n.snap(pt + NowPlaying.STALE_PLAYING_MS + 1).active);
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(0, hudBe1(2)))));
        is("np live pause accepted", true, n.feed(pkt, 0, pkt.length, pt + 1));
        is("np idle survives playing limit", true, n.snap(pt + 1 + NowPlaying.STALE_PLAYING_MS + 1000).active);
        is("np idle fresh at limit", true, n.snap(pt + 1 + NowPlaying.STALE_IDLE_MS).active);
        is("np idle stale after limit", false, n.snap(pt + 1 + NowPlaying.STALE_IDLE_MS + 1).active);

        // 제목 없이 재생 상태만 와도 숨김
        NowPlaying e = new NowPlaying();
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(0, hudBe1(1)))));
        is("np status only accepted", true, e.feed(pkt, 0, pkt.length, 100));
        is("np status only hidden", false, e.snap(100).active);

        // 제목 표시 창: 제목이 바뀐 뒤 5초, 그리고 곡 길이를 알면 끝나기 5초 전부터
        NowPlaying tv = new NowPlaying();
        long t0 = 20000;
        byte[] tx = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("Song X")), hudTlv(4, hudBe32(100000)))),
            hudTlv(1, hudCat(hudTlv(0, hudBe1(1)), hudTlv(1, hudBe32(1000)))));
        is("np title window update accepted", true, tv.feed(tx, 0, tx.length, t0));
        s = tv.snap(t0);
        is("np title visible at change", true, s.titleVisible(t0));
        is("np title visible 5s after change", true, s.titleVisible(t0 + NowPlaying.TITLE_AFTER_MS));
        is("np title hidden after 5s", false, s.titleVisible(t0 + NowPlaying.TITLE_AFTER_MS + 1));
        // 곡 중간(남은 시간 60초)에는 제목 숨김
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(1, hudBe32(40000)))));
        is("np mid elapsed accepted", true, tv.feed(pkt, 0, pkt.length, t0 + 10000));
        s = tv.snap(t0 + 10000);
        is("np mid title hidden", false, s.titleVisible(t0 + 10000));
        // 끝나기 6초 전: 아직 숨김, 5초 전: 표시
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(1, hudBe32(94000)))));
        is("np near end 6s accepted", true, tv.feed(pkt, 0, pkt.length, t0 + 20000));
        is("np 6s before end hidden", false, tv.snap(t0 + 20000).titleVisible(t0 + 20000));
        pkt = npPkt(hudTlv(1, hudCat(hudTlv(1, hudBe32(95000)))));
        is("np near end 5s accepted", true, tv.feed(pkt, 0, pkt.length, t0 + 21000));
        is("np 5s before end shown", true, tv.snap(t0 + 21000).titleVisible(t0 + 21000));
        is("np 4s before end shown", true, tv.snap(t0 + 21000).titleVisible(t0 + 22000));
        // 새 곡: 길이를 안 주면 길이 모름 → 바뀐 뒤 5초만
        pkt = npPkt(hudTlv(0, hudCat(hudTlv(1, hudStr("Song Y")))));
        is("np next title accepted", true, tv.feed(pkt, 0, pkt.length, t0 + 30000));
        s = tv.snap(t0 + 30000);
        is("np next title visible at change", true, s.titleVisible(t0 + 30000));
        is("np next title visible 5s later", true, s.titleVisible(t0 + 30000 + NowPlaying.TITLE_AFTER_MS));
        is("np next title hidden after 5s", false, s.titleVisible(t0 + 30000 + NowPlaying.TITLE_AFTER_MS + 1));
        eq("np next title unknown duration", -1L, s.duration);

        Properties p = new Properties();
        State st = new State();
        st.mediaNaviX = 310; st.mediaNaviY = 80; st.mediaCpX = 320; st.mediaCpY = 12;
        st.save(p);
        State r = State.load(p);
        is("state saved media window", "310|80|320|12", p.getProperty("mediawin"));
        eq("media window reload x", 310, r.mediaNaviX);
        eq("media window reload y", 80, r.mediaNaviY);
        eq("media window reload cp x", 320, r.mediaCpX);
        eq("media window reload cp y", 12, r.mediaCpY);
        p.setProperty("mediawin", "800|-5|9999|480");
        r = State.load(p);
        eq("media window x clamps", 799, r.mediaNaviX);
        eq("media window y clamps", 0, r.mediaNaviY);
        eq("media window cp x clamps", 799, r.mediaCpX);
        eq("media window cp y clamps", 479, r.mediaCpY);
        p.remove("mediawin");
        eq("media window default", 416, State.load(p).mediaCpX);
        eq("media window default y", 52, State.load(p).mediaNaviY);
    }


    static void dyno() {
        Dyno d = new Dyno();
        is("dyno rpm 950", 1000, Dyno.rpmBand(950));
        is("dyno rpm 1049", 1000, Dyno.rpmBand(1049));
        is("dyno rpm 1950", 2000, Dyno.rpmBand(1950));
        is("dyno rpm 2049", 2000, Dyno.rpmBand(2049));
        is("dyno rpm 4000", 4000, Dyno.rpmBand(4000));
        is("dyno rpm 4001 high 4250", 4250, Dyno.rpmBand(4001));
        is("dyno rpm 4250 high", 4250, Dyno.rpmBand(4250));
        is("dyno rpm 4350 high 4500", 4500, Dyno.rpmBand(4350));
        is("dyno rpm 4549 high 4750", 4750, Dyno.rpmBand(4549));
        is("dyno rpm 5500 high max", 5500, Dyno.rpmBand(5500));
        is("dyno rpm 949 ignore", -1, Dyno.rpmBand(949));
        is("dyno rpm 5501 ignore", -1, Dyno.rpmBand(5501));
        is("dyno rpm NaN ignore", -1, Dyno.rpmBand(Double.NaN));
        is("dyno load 0 L1", 0, Dyno.loadBand(0));
        is("dyno load 49.9 L1", 0, Dyno.loadBand(49.9));
        is("dyno load 50 L2", 1, Dyno.loadBand(50));
        is("dyno load 79.9 L2", 1, Dyno.loadBand(79.9));
        is("dyno load 80 L3", 2, Dyno.loadBand(80));
        is("dyno load 89.9 L3", 2, Dyno.loadBand(89.9));
        is("dyno load 90 L4", 3, Dyno.loadBand(90));
        is("dyno load 100 L4", 3, Dyno.loadBand(100));
        is("dyno load 101 ignore", -1, Dyno.loadBand(101));
        is("dyno load -1 ignore", -1, Dyno.loadBand(-1));
        is("dyno load names", "L1,L2,L3,L4", Dyno.loadBandName(0) + "," + Dyno.loadBandName(1) + "," + Dyno.loadBandName(2) + "," + Dyno.loadBandName(3));
        is("dyno parse band", 3, Dyno.parseLoadBand("L4"));
        is("dyno parse band L3", 2, Dyno.parseLoadBand("L3"));
        is("dyno high load bands", true, Dyno.highLoad(2) && Dyno.highLoad(3) && !Dyno.highLoad(1));
        is("dyno file name", "dyno_2026-12.csv", Dyno.fileName("2026-12"));
        is("dyno bucket count", 148, Dyno.CELLS);
        is("dyno range", "1000..4000", Dyno.RPM_FIRST + ".." + Dyno.RPM_LAST);
        is("dyno high range", "4250..5500/250", Dyno.HIGH_FIRST + ".." + Dyno.HIGH_LAST + "/" + Dyno.HIGH_STEP);
        is("dyno bands", 37, Dyno.RPM_BANDS);
        is("dyno rpmAt high", 4500, Dyno.rpmAt(Dyno.rpmIndex(4500)));
        is("dyno filter constants", "500,40.0,3", Dyno.SHIFT_HOLD_MS + "," + Dyno.LOAD_JUMP + "," + Dyno.MIN_HITS);

        d.clear();
        is("dyno torque<=0 ignored", false, d.add(2000, 60, 0, 50, 1000, "D5"));
        is("dyno hp<=0 ignored", false, d.add(2000, 60, 300, 0, 1000, "D5"));
        is("dyno add 1", true, d.add(2000, 60, 400, 40, 1000, "D5"));
        is("dyno add 2", true, d.add(2010, 65, 420, 44, 3000, "D5"));
        is("dyno add 3", true, d.add(2049, 79, 440, 48, 5000, "D5"));
        int ri = 10, lb = 1; // 2000 rpm, L2
        eq("dyno hits", 3, d.hits(ri, lb));
        near("dyno torque avg", 420, d.torqueAvg(ri, lb), 1e-6);
        near("dyno torque max", 440, d.torqueMax(ri, lb), 1e-6);
        near("dyno hp avg", 44, d.hpAvg(ri, lb), 1e-6);
        near("dyno hp max", 48, d.hpMax(ri, lb), 1e-6);
        is("dyno total hits", 3L, d.totalHits());
        is("dyno last cell rpm", 10, d.lastRpmIndex());
        is("dyno last cell load", 1, d.lastLoadBand());
        is("dyno last at", 5000L, d.lastAt());
        is("dyno ignored keeps last", false, d.add(2000, 60, 0, 40, 6000, "D5"));
        is("dyno last unchanged", 5000L, d.lastAt());
        is("dyno visible L2 3 hits", true, d.visible(ri, lb));

        // 변속 직후 500ms 필터
        d.clear();
        is("dyno clear last", -1, d.lastRpmIndex());
        is("dyno gear start", true, d.add(2000, 60, 400, 40, 10000, "D5"));
        is("dyno gear change frame skipped", false, d.add(2000, 60, 400, 40, 12000, "D4"));
        is("dyno within 500ms skipped", false, d.add(2000, 60, 400, 40, 12499, "D4"));
        is("dyno at 500ms accepted", true, d.add(2000, 60, 400, 40, 12500, "D4"));
        is("dyno shift hits", 2L, d.hits(ri, lb));

        // 부하 급변(>=40%p) 첫 프레임 필터(저·중부하): 30 -> 75 skipped, 76 accepted
        d.clear();
        is("dyno load start", true, d.add(2000, 30, 400, 40, 10000, null));
        is("dyno load jump skipped", false, d.add(2000, 75, 400, 40, 12000, null));
        is("dyno load after jump accepted", true, d.add(2000, 76, 400, 40, 14000, null));
        is("dyno load jump L1", 1L, d.hits(ri, 0));
        is("dyno load jump L2", 1L, d.hits(ri, 1));
        is("dyno load jump total", 2L, d.totalHits());

        // 고부하(L3·L4, 부하 80% 이상)는 변속·팁인 급변 프레임도 버리지 않고, 1회부터 보인다
        d.clear();
        is("dyno wot start", true, d.add(2000, 30, 400, 40, 10000, "D5"));
        is("dyno wot shift kept", true, d.add(3800, 90, 360, 195, 12000, "D4"));
        is("dyno wot load jump kept", true, d.add(4000, 99, 350, 199, 14000, "D4"));
        is("dyno wot hits", 3L, d.totalHits());
        is("dyno visible L1 needs 3", false, d.visible(10, 0));
        is("dyno visible L4 needs 1", true, d.visible(28, 3) && d.visible(30, 3));
        is("dyno wot min hits constant", 1, Dyno.MIN_HITS_WOT);
        // L3(80~90)도 고부하 대역: 변속 직후 프레임을 버리지 않고 1회부터 보인다
        d.clear();
        is("dyno l3 shift start", true, d.add(2000, 30, 400, 40, 20000, "D5"));
        is("dyno l3 shift kept", true, d.add(2800, 85, 400, 159, 22000, "D4"));
        is("dyno visible L3 needs 1", true, d.visible(18, 2));

        // CSV 왕복
        d.clear();
        d.add(2000, 60, 400, 40, 1000, "D5");
        d.add(2000, 60, 420, 44, 3000, "D5");
        d.add(2000, 60, 440, 48, 5000, "D5");
        d.add(3000, 85, 450, 192.2, 7000, "D5");
        d.add(3500, 95, 300, 149.5, 8000, "D5");
        String csv = d.toCsv("2026-12");
        String[] lines = csv.trim().split("\r?\n");
        is("dyno csv header", Dyno.HEADER, lines[0]);
        is("dyno csv 148 rows", 149, lines.length);
        is("dyno csv first row", "2026-12,1000,L1,0,0.0,0.0,0.0,0.0", lines[1]);
        String[] a = lines[42].split(",", -1);
        is("dyno csv row month", "2026-12", a[0]);
        is("dyno csv row rpm", "2000", a[1]);
        is("dyno csv row load", "L2", a[2]);
        is("dyno csv row hits", "3", a[3]);
        is("dyno csv row tq avg", "420.0", a[4]);
        is("dyno csv row tq max", "440.0", a[5]);
        is("dyno csv row hp avg", "44.0", a[6]);
        is("dyno csv row hp max", "48.0", a[7]);
        Dyno e = new Dyno();
        is("dyno csv load count", 148, e.loadCsv(csv));
        is("dyno csv round hits", 3L, e.hits(10, 1));
        near("dyno csv round tq avg", 420, e.torqueAvg(10, 1), 1e-6);
        near("dyno csv round tq max", 440, e.torqueMax(10, 1), 1e-6);
        near("dyno csv round hp max", 48, e.hpMax(10, 1), 1e-6);
        is("dyno csv low cell kept", 1L, e.hits(20, 2));
        is("dyno csv L4 kept", 1L, e.hits(25, 3));
        is("dyno csv bad rows ignored", 0, new Dyno().loadCsv(Dyno.HEADER + "\nx,1,2,3,4,5,6,7\n"));
        // 예전 100 rpm 108줄 CSV: 4100·4200 → 4250(합침), 4350 → 4500
        int ri4250 = Dyno.rpmIndex(4250), ri4500 = Dyno.rpmIndex(4500);
        is("dyno new high indexes", true, ri4250 == 31 && ri4500 == 32 && Dyno.rpmAt(ri4500) == 4500);
        Dyno old = new Dyno();
        String oldCsv = Dyno.HEADER + "\r\n"
            + "2026-12,4100,L3,2,300.0,310.0,150.0,160.0\r\n"
            + "2026-12,4200,L3,1,300.0,320.0,150.0,170.0\r\n"
            + "2026-12,4350,L3,1,290.0,290.0,140.0,140.0\r\n";
        is("dyno old csv rows loaded", 3, old.loadCsv(oldCsv));
        is("dyno old 4100+4200 merged 4250", 3L, old.hits(ri4250, 3));
        near("dyno old 4250 avg", 300, old.torqueAvg(ri4250, 3), 1e-6);
        near("dyno old 4250 max", 320, old.torqueMax(ri4250, 3), 1e-6);
        is("dyno old 4350 -> 4500", 1L, old.hits(ri4500, 3));
        is("dyno old L3 moves to new L4", 0L, old.hits(ri4250, 2));
    }

    // ---- 클러스터 TBT(0x4d1) 거리/방향 변환 ----
    static void clusterTbt() {
        ClusterTbt.Dist d = ClusterTbt.parseDistance("7.8km", 7800, Hud.UNIT_KM);
        eq("tbt 7.8km whole", 7, d.whole);
        eq("tbt 7.8km frac", 8, d.frac);
        eq("tbt 7.8km scale", ClusterTbt.SCALE_KM, d.scale);
        d = ClusterTbt.parseDistance("19km", 19000, Hud.UNIT_KM);
        eq("tbt 19km whole", 19, d.whole);
        eq("tbt 19km frac", 0, d.frac);
        eq("tbt 19km scale", ClusterTbt.SCALE_KM, d.scale);
        d = ClusterTbt.parseDistance("99km", 99000, Hud.UNIT_KM);
        eq("tbt 99km whole", 99, d.whole);
        eq("tbt 99km scale", ClusterTbt.SCALE_KM, d.scale);
        d = ClusterTbt.parseDistance("540m", 540, Hud.UNIT_METERS);
        eq("tbt 540m whole", 540, d.whole);
        eq("tbt 540m frac", 0, d.frac);
        eq("tbt 540m scale", ClusterTbt.SCALE_M, d.scale);
        d = ClusterTbt.parseDistance("385m", 385, Hud.UNIT_METERS);
        eq("tbt 385m whole", 385, d.whole);
        eq("tbt 385m scale", ClusterTbt.SCALE_M, d.scale);
        d = ClusterTbt.parseDistance("1.5mi", 2414, Hud.UNIT_MILES);
        eq("tbt 1.5mi whole", 1, d.whole);
        eq("tbt 1.5mi frac", 5, d.frac);
        eq("tbt 1.5mi scale", ClusterTbt.SCALE_MI, d.scale);
        d = ClusterTbt.parseDistance("600ft", 600, Hud.UNIT_FEET);
        eq("tbt 600ft whole", 600, d.whole);
        eq("tbt 600ft scale", ClusterTbt.SCALE_FT, d.scale);
        d = ClusterTbt.parseDistance("20yd", 20, Hud.UNIT_YARDS);
        eq("tbt 20yd whole", 20, d.whole);
        eq("tbt 20yd scale", ClusterTbt.SCALE_YD, d.scale);
        // 문자열이 없을 때 숫자 거리 fallback: 7800 + km로 와도 실제 값은 미터로 보고 7.8km로 변환
        d = ClusterTbt.parseDistance("", 7800, Hud.UNIT_KM);
        eq("tbt fallback 7800 whole", 7, d.whole);
        eq("tbt fallback 7800 frac", 8, d.frac);
        eq("tbt fallback 7800 scale", ClusterTbt.SCALE_KM, d.scale);
        d = ClusterTbt.parseDistance("", 385, Hud.UNIT_METERS);
        eq("tbt fallback 385 whole", 385, d.whole);
        eq("tbt fallback 385 scale", ClusterTbt.SCALE_M, d.scale);
        // 방향 코드: 0x24 좌, 0x0C 우, 0x2A 좌측살짝, 0x06 우측살짝, 0x1E 좌급, 0x12 우급
        eq("tbt dir left", 0x24, ClusterTbt.direction(1, 1));
        eq("tbt dir right", 0x0C, ClusterTbt.direction(2, 2));
        eq("tbt dir left keep", 0x24, ClusterTbt.direction(13, 1));
        eq("tbt dir slight left", 0x2A, ClusterTbt.direction(49, 3));
        eq("tbt dir slight right", 0x06, ClusterTbt.direction(50, 4));
        eq("tbt dir sharp left", 0x1E, ClusterTbt.direction(47, 1));
        eq("tbt dir sharp right", 0x12, ClusterTbt.direction(48, 2));
        eq("tbt dir u-turn", 0x24, ClusterTbt.direction(4, 5));
        eq("tbt dir straight", 0x00, ClusterTbt.direction(3, 0));
        eq("tbt dir roundabout", 0x00, ClusterTbt.direction(6, 6));
        eq("tbt dir unknown", 0x00, ClusterTbt.direction(255, 0));
        // 우측 바(남은 거리 접근 바): 일반 350m, 고속도로 1050m 기준 0..10
        ClusterTbt.Dist dd = ClusterTbt.parseDistance("250m", 250, Hud.UNIT_METERS);
        eq("tbt bar 250m", 7, ClusterTbt.barLevel(dd, false));
        dd = ClusterTbt.parseDistance("350m", 350, Hud.UNIT_METERS);
        eq("tbt bar 350m full", 10, ClusterTbt.barLevel(dd, false));
        dd = ClusterTbt.parseDistance("1km", 1000, Hud.UNIT_METERS);
        eq("tbt bar far capped", 10, ClusterTbt.barLevel(dd, false));
        dd = ClusterTbt.parseDistance("0m", 0, Hud.UNIT_METERS);
        eq("tbt bar zero", 0, ClusterTbt.barLevel(dd, false));
        dd = ClusterTbt.parseDistance("525m", 525, Hud.UNIT_METERS);
        eq("tbt bar highway 525m", 5, ClusterTbt.barLevel(dd, true));
        dd = ClusterTbt.parseDistance("1.5km", 1500, Hud.UNIT_METERS);
        eq("tbt bar highway 1.5km capped", 10, ClusterTbt.barLevel(dd, true));
        is("tbt highway road", true, ClusterTbt.isHighway("당진영덕고속도로", 3));
        is("tbt highway ramp type", true, ClusterTbt.isHighway("충주", 22));
        is("tbt normal road", false, ClusterTbt.isHighway("테헤란로", 1));
    }

    public static void main(String[] a) throws Exception {
        drive();
        formulas();
        trip();
        regen();
        odometer();
        settings();
        realCar();
        upgrade();
        verifiedFirst();
        gaps();
        retry();
        audit();
        obd();
        elm();
        maint();
        text();
        stage1();
        v32();
        v33();
        v34();
        v341();
        v342();
        v344();
        v345();
        v346();
        v347();
        v353();
        v349();
        hud();
        clusterTbt();
        nowPlaying();
        sniff();
        auto();
        theme();
        dyno();
        tone();
        System.out.println(n + " checks, " + bad + " failed");
        if (bad > 0) System.exit(1);
    }
}
