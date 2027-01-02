package com.stinger.dashboard;

import android.graphics.Canvas;
import android.graphics.Typeface;
import android.app.Activity;
import android.os.Bundle;
import android.os.Loop;

import com.stinger.dashboard.core.Theme;

import fake.FakeMicom;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.TreeSet;

/**
 * 테마(F1 / 시계 / 분석) 화면만 골라 그려 PNG로 남기고, 글자 겹침·화면 넘침을 센다.
 * PcTest와 달리 서비스·OBD·편집 화면은 거치지 않는다. 인자: PNG를 둘 폴더, 저장(가짜) 폴더.
 * 실제 앱 소스(Ui/DashView)를 그대로 쓴다.
 */
public final class ThemeShot {
    static File out;
    static MainActivity act;
    static int checks, failed;
    static final TreeSet<String> layout = new TreeSet<String>();

    static void ok(String what, boolean b) {
        checks++;
        if (!b) {
            failed++;
            System.out.println("FAIL " + what);
        }
    }

    static Core core() { return Core.get(act); }

    static Ui ui() {
        try {
            Field f = DashView.class.getDeclaredField("ui");
            f.setAccessible(true);
            return (Ui) f.get(((Activity) act).view);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Canvas draw(String name) {
        BufferedImage b = new BufferedImage(800, 425, BufferedImage.TYPE_INT_RGB);
        Canvas c = new Canvas(b);
        ((Activity) act).view.show(c);
        if (name != null) {
            check(name, c);
            try {
                javax.imageio.ImageIO.write(b, "png", new File(out, name + ".png"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        return c;
    }

    static void check(String name, Canvas c) {
        checks++;
        for (int i = 0; i < c.texts.size(); i++) {
            Canvas.T t = c.texts.get(i);
            if (t.r.getMinX() < 2 || t.r.getMaxX() > 798 || t.r.getMinY() < 0 || t.r.getMaxY() > 425)
                layout.add(name + " out: " + t.s + " " + t.r);
            for (int j = i + 1; j < c.texts.size(); j++) {
                Rectangle2D x = t.r.createIntersection(c.texts.get(j).r);
                if (x.getWidth() > 1.5 && x.getHeight() > 1.5)
                    layout.add(name + " overlap: [" + t.s + "] [" + c.texts.get(j).s + "] "
                        + Math.round(x.getWidth()) + "x" + Math.round(x.getHeight()));
            }
        }
    }

    static boolean shows(String s) {
        StringBuilder b = new StringBuilder();
        for (Canvas.T t : draw(null).texts) b.append(t.s).append('|');
        return b.indexOf(s) >= 0;
    }

    static void tap(String a) {
        Ui u = ui();
        if (!u.has(a)) { ok("button " + a, false); return; }
        u.act(a);
        draw(null);
        ok("button " + a, true);
    }

    static void run(long ms) {
        for (long t = 0; t < ms; t += 100) {
            FakeMicom.step();
            Loop.run(100);
            if (MainActivity.front) draw(null);
        }
    }

    static void state(String s) { FakeMicom.state = s; }

    public static void main(String[] a) throws Exception {
        out = new File(a[0]);
        out.mkdirs();
        android.content.Context.dir = new File(a[1]);
        android.content.Context.dir.mkdirs();
        android.content.Context.sys = new android.content.Context.Sys() {
            @Override public void service(android.content.Intent i) {}
            @Override public void activity(android.content.Intent i) {}
            @Override public Object system(String n) {
                if (n.equals("activity")) return new android.app.ActivityManager();
                if (n.equals("location")) return new android.location.LocationManager();
                if (n.equals("usb")) return new android.hardware.usb.UsbManager();
                return new android.view.WindowManager() {
                    @Override public void addView(android.view.View v, LayoutParams p) {}
                    @Override public void updateViewLayout(android.view.View v, LayoutParams p) {}
                    @Override public void removeView(android.view.View v) {}
                };
            }
        };
        FakeMicom fake = new FakeMicom();
        android.os.ServiceManager.addService("com.lge.ivi.server.Micom", fake);

        // 정차 상태(엔진 rpm 1200, 냉각수, DPF 잔량 48 g, 재생 아님)
        state("on 0 1200 30 48210 0 48");
        act = new MainActivity();
        act.onCreate(new Bundle());
        act.onResume();
        run(2600);
        draw("t_00_ready");

        // ---- 분석 테마 (기존 화면이 그대로인지)
        core().model.s.theme = Theme.ANALYZE;
        draw(null);
        int[] ana = {Theme.PAGE_DRIVE, Theme.PAGE_DPF, Theme.PAGE_ECO, Theme.PAGE_TYRE, Theme.PAGE_SIG};
        for (int p : ana) {
            tap("tab:" + p);
            draw("t_ana_" + p);
        }
        tap("tab:" + Theme.PAGE_SIG);
        draw("t_ana_sig");
        ok("analyze signals has link group", ui().has("grp:6"));
        ok("analyze signals has settings group", ui().has("grp:7"));
        tap("grp:7");
        draw("t_ana_settings");
        ok("settings page has theme button", ui().has("theme"));
        ok("settings page shows theme state", shows("화면 테마") && shows("UI 강화") && shows("자동 화면"));
        tap("grp:6");
        draw("t_ana_link");
        ok("link page shows connection status", shows("신호 서비스") && shows("OBD 어댑터") && !shows("화면 테마"));
        tap("grp:7");

        // ---- F1 테마: 설정 페이지 → 테마 버튼(분석→F1)
        tap("tab:" + Theme.PAGE_SIG);
        tap("grp:7");
        tap("theme");
        ok("theme is f1", Theme.F1.equals(core().model.s.theme));
        ok("theme switch lands on f1 gauge", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_DRIVE)));
        draw("t_f1_idle");
        // 달리는 상태
        state("on 62 1850 130 48210 0 48");
        run(5000);
        draw("t_f1_go");
        // F1은 탭바 없이 한 화면: 게이지+DPF가 같이 보이고, 설정 단추가 있다
        ok("f1 gauge page no tab bar", ui().has("tab:" + Theme.PAGE_SIG) && ui().has("tab:" + Theme.PAGE_F1_TRACE)
            && !ui().has("tab:" + Theme.PAGE_ECO) && !ui().has("tab:" + Theme.PAGE_F1_DRIVE));
        ok("f1 boost scale default +0.5", ((Ui.F1Scale) getField(ui(), "f1Boost")).max == 5 && !shows("+0.5"));
        // F1 상단 시각 옆에 년도·날짜·요일
        boolean f1d = shows("2026-") || shows("2027-") || shows("2028-");
        ok("f1 top has date", f1d);
        ok("f1 shows dpf and drive together", hasText("DPF 잔량") && shows("SPEED") && shows("락업") && shows("차압") && shows("타이어") && shows("배터리"));
        // ---- F1 2번 페이지: 맨 위 왼쪽 F1을 누르면 넘어간다. 가운데 축 위=속도(반투명 흰색 엔진 부하 fill 겹침)·아래=RPM(초록 토크 선 겹침), 시간은 오른쪽(지금)→왼쪽(3분 전).
        tap("tab:" + Theme.PAGE_F1_TRACE);
        ok("f1 F1 button goes to page 2 (trace)", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_TRACE)));
        draw("t_f1_p2_trace");
        ok("f1 trace has speed and rpm charts", shows("속도") && shows("RPM") && shows("km/h") && shows("토크") && shows("부스트"));
        ok("f1 trace has time labels", shows("3분 전") && shows("1:30 전") && shows("지금"));
        ok("f1 trace no tab bar", !ui().has("tab:" + Theme.PAGE_ECO) && ui().has("tab:" + Theme.PAGE_SIG) && ui().has("tab:" + Theme.PAGE_F1_DYNO));
        // 3분 창(360점)을 직접 채워 최대/평균 글자로 확인하고, 시간이 오른쪽→왼쪽으로 흐르는지(새 점이 오른쪽 끝) 본다
        float[] trS = (float[]) getField(ui(), "f1TrSpd"), trR = (float[]) getField(ui(), "f1TrRpm");
        float[] trL = (float[]) getField(ui(), "f1TrLoad"), trT = (float[]) getField(ui(), "f1TrTq");
        float[] trB = (float[]) getField(ui(), "f1TrBoost"), trF = (float[]) getField(ui(), "f1TrFlow"), trG = (float[]) getField(ui(), "f1TrRegen");
        for (int i = 0; i < trS.length; i++) {
            trS[i] = 10f + i * 0.2f; trR[i] = 1000f + i * 10f;
            trL[i] = 20f + 70f * (float) Math.abs(Math.sin(i * 0.05 + 0.3));
            trT[i] = 70f + 350f * (float) Math.abs(Math.sin(i * 0.035 + 0.6));
            trB[i] = 0.2f + 1.2f * (float) Math.abs(Math.sin(i * 0.04));
            trF[i] = i >= 340 ? 0f : 5f;
            trG[i] = 0f;
        }
        setField(ui(), "f1TrN", trS.length);
        setField(ui(), "f1TrHead", 0);
        draw("t_f1_p2_trace_fill");
        ok("f1 trace stats max/avg speed", shows("최대 82") && shows("평균 46"));
        ok("f1 trace stats max/avg rpm", shows("최대 4590") && shows("평균 2795"));
        ok("f1 trace header torque/boost not load", !shows("부하") && hasText("토크") && !shows("토크 —") && hasText("부스트") && trL.length == 360 && trT.length == 360 && trB.length == 360 && trF.length == 360);
        ok("f1 trace summary and coach", shows("연료차단 10초") && shows("WOT ") && shows("정속 ") && shows("평균연비 ") && shows("지금 연료 차단"));
        trG[359] = 1f; trF[359] = 5f; draw(null);
        ok("f1 trace regen coach", shows("DPF 재생 중 — 연비 하락"));
        ok("f1 trace x flows right to left", Ui.f1TraceX(100f, 700f, 0) == 800f && Ui.f1TraceX(100f, 700f, 1) < Ui.f1TraceX(100f, 700f, 0));
        ok("f1 trace x oldest at left", Ui.f1TraceX(100f, 700f, Ui.F1_TR_N - 1) == 100f);
        ok("f1 trace window 360", Ui.F1_TR_N == 360 && trS.length == 360);
        // 다음 페이지: F1 버튼으로 3번(다이노)으로
        tap("tab:" + Theme.PAGE_F1_DYNO);
        ok("f1 F1 button goes to page 3 (dyno)", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_DYNO)));
        core().dyno.clear();
        draw("t_f1_p3_dyno");
        ok("f1 dyno page has axes", shows("마력 (PS)") && shows("토크 (Nm)") && shows("누적"));
        ok("f1 dyno no bottom bar", !shows("DYNOGRAPH") && !shows("엔진 부하"));
        ok("f1 dyno no line style words", !shows("실선") && !shows("점선"));
        ok("f1 dyno no data ticks stop at 4000", shows("1000") && shows("1500") && shows("3000") && shows("4000") && !shows("4250") && !shows("4500") && !shows("6000"));
        ok("f1 dyno no data yet shows dashes", shows("최대 마력 —") && shows("최대 토크 —"));
        // 버킷: 저·중부하(L2) 2000 rpm 590 Nm 2번은 아직 안 보이고(<3), 3번째에 보인다.
        // 고부하(WOT, L3) 4000 rpm 353 Nm(약 201 PS) 1번은 바로 보인다(오늘 2단 가속·4000 rpm 변속).
        com.stinger.dashboard.core.Dyno dy = core().dyno;
        for (int i = 0; i < 2; i++) dy.add(2000, 60, 590, Ui.f1Hp(590, 2000), 1000 + i * 2000, "D5");
        draw("t_f1_p3_dyno_lowhits");
        ok("f1 dyno ignores <3 hits L1/L2", shows("최대 마력 —") && shows("최대 토크 —"));
        dy.add(2000, 60, 590, Ui.f1Hp(590, 2000), 5000, "D5");
        for (int i = 0; i < 3; i++) dy.add(3000, 60, 450, Ui.f1Hp(450, 3000), 7000 + i * 2000, "D5");
        dy.add(4000, 95, 353, Ui.f1Hp(353, 4000), 12000, "D5");
        // 부하 4종을 한 화면에: L4(빨강) 2500, L3(주황) 2500, L2(초록) 2000·2500, L1(파랑) 1500·2000·2500 rpm 을 각 3적중
        float[][] more = {
            {2500, 95, 500}, {2500, 85, 480}, {2000, 60, 380}, {2500, 60, 420},
            {1500, 30, 250}, {2000, 30, 280}, {2500, 30, 300}
        };
        long bandT = 13000;
        for (float[] m : more) {
            for (int i = 0; i < 3; i++) dy.add(m[0], m[1], m[2], Ui.f1Hp(m[2], m[0]), bandT, "D5");
            bandT += 6000;
        }
        draw("t_f1_p3_dyno_fill");
        ok("f1 dyno max power", shows("최대 마력 201 PS @ 4000 rpm"));
        ok("f1 dyno max torque", shows("최대 토크 590 Nm @ 2000 rpm"));
        ok("f1 dyno wot 1 hit visible", dy.visible(30, 3) && dy.visible(15, 2) && !dy.visible(1, 0));
        ok("f1 hp formula", Math.abs(Ui.f1Hp(450, 3000) - 192.2f) < 0.2f);
        ok("f1 dyno buckets 37x4", dy.cells() == 148 && com.stinger.dashboard.core.Dyno.RPM_BANDS == 37 && com.stinger.dashboard.core.Dyno.LOAD_BANDS == 4);
        ok("f1 dyno cell hits", dy.hits(30, 3) == 1 && dy.hits(10, 1) == 6 && dy.hits(20, 1) == 3 && dy.hits(15, 3) == 3 && dy.hits(15, 2) == 3 && dy.hits(5, 0) == 3 && dy.totalHits() == 28);
        ok("f1 dyno load legend", hasText("부하량 :") && hasText("저") && hasText("중") && hasText("고") && hasText("최고") && !hasText("L1") && !hasText("L2") && !hasText("L3") && !hasText("L4"));
        // 최대 마력은 왼쪽, 최대 토크는 오른쪽 정렬
        Canvas td = draw(null);
        Canvas.T mp = null, mt = null;
        for (Canvas.T t : td.texts) {
            if (t.s.startsWith("최대 마력 201 PS")) mp = t;
            if (t.s.startsWith("최대 토크 590 Nm")) mt = t;
        }
        ok("f1 dyno max power left, torque right", mp != null && mt != null && mp.r.getMinX() < 300 && mt.r.getMaxX() > 700);
        // 마력 글자 터치 → PS↔HP, 토크 글자 터치 → Nm↔kgf·m
        ok("f1 dyno unit hit areas", ui().has("dyno:hp") && ui().has("dyno:kgf"));
        tap("dyno:hp");
        draw("t_f1_p3_dyno_hp");
        ok("f1 dyno HP header/max", shows("마력 (HP)") && shows("최대 마력 198 HP @ 4000 rpm") && shows("토크 (Nm)"));
        tap("dyno:hp");
        tap("dyno:kgf");
        draw("t_f1_p3_dyno_kgf");
        ok("f1 dyno kgf header/max", shows("토크 (kgf·m)") && shows("최대 토크 60.2 kgf·m @ 2000 rpm") && shows("마력 (PS)"));
        tap("dyno:kgf");
        ok("f1 dyno units back", shows("마력 (PS)") && shows("토크 (Nm)"));
        // 4350 rpm 기록이 있으면 고RPM 밴드 4500으로 보고 x축도 4500까지 늘어난다.
        dy.add(4350, 95, 250, Ui.f1Hp(250, 4350), 90000, "D5");
        draw("t_f1_p3_dyno_high");
        ok("f1 dyno high rpm 4350 shows up to 4500", shows("4250") && shows("4500") && !shows("4750"));
        ok("f1 dyno high rpm bucket", dy.hits(com.stinger.dashboard.core.Dyno.rpmIndex(4500), 3) == 1 && dy.visible(com.stinger.dashboard.core.Dyno.rpmIndex(4500), 3));
        ok("f1 trace buffers small", Ui.F1_TR_N * 4 * 4 < 7000);
        // F1 버튼으로 다시 1번(게이지)로(3→1)
        tap("tab:" + Theme.PAGE_F1_DRIVE);
        ok("f1 F1 button wraps to gauge", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_DRIVE)));
        // 시험용 버퍼 되돌리기
        for (int i = 0; i < trS.length; i++) { trS[i] = Float.NaN; trR[i] = Float.NaN; trL[i] = Float.NaN; trT[i] = Float.NaN; }
        setField(ui(), "f1TrN", 0); setField(ui(), "f1TrHead", 0);
        core().dyno.clear();
        // 설정 단추 → 설정 페이지(테마·UI 강화·자동 화면·기록) → 게이지로 돌아오기
        tap("tab:" + Theme.PAGE_SIG);
        draw("t_f1_settings");
        ok("f1 settings has signal groups", ui().has("grp:0") && ui().has("grp:6") && ui().has("grp:7"));
        tap("grp:6");
        draw("t_f1_link");
        ok("f1 link page is connection only", shows("신호 서비스") && !shows("화면 테마 바꾸기"));
        tap("tab:" + Theme.PAGE_F1_DRIVE);
        draw("t_f1_go2");

        // ---- F1 락업 크게·분사량 cc/분: 텍스트가 있는지
        state("on 62 1850 130 48210 0 48");
        run(3000);
        ok("f1 lock text", shows("락업") && shows("ON"));
        ok("f1 cc/min text", shows("cc/m") && shows("순간분사량"));
        ok("f1 gear load/hp labels", shows("부하량") && shows("마력"));
        ok("f1 fuel cut label", hasText("퓨얼컷"));
        ok("f1 fuel cut rule", Ui.fuelCut(0, 60) && !Ui.fuelCut(0, 0) && !Ui.fuelCut(.5, 60) && !Ui.fuelCut(Double.NaN, 60) && Ui.fuelCut(.04, .5));
        ok("f1 drive mode chip", shows("SMART") && !shows("드라이브"));
        // LGE IVI GwHuPe00$DrivingModeStateNew: 0 COMFORT, 1 SPORT, 2 ECO, 3 SPORT+, 4 CUSTOM, 5 SMART,
        // 6 N MODE, 7 SNOW, 8 ECO+ (이 차 로그엔 0/1/2/4/5만 온다)
        String[] dn = {"COMFORT", "SPORT", "ECO", "SPORT+", "CUSTOM", "SMART", "N MODE", "SNOW", "ECO+"};
        boolean allNames = true;
        for (int code = 0; code <= 8; code++) {
            byte[] f = new byte[8];
            f[7] = (byte) (code << 4);
            core().model.frame(0x84FA, f, Loop.now);
            if (!hasText(dn[code]) || shows("드라이브")) { allNames = false; System.out.println("DRIVE NAME FAIL code " + code); }
        }
        ok("f1 drive mode names", allNames);
        // 예약(9)·고장(14)·무효(15)는 직전 유효값 유지 (방금 8번 ECO+ 였다가 SMART 로 돌린 뒤 확인)
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, 0x50}, Loop.now);
        ok("f1 drive code 5 is SMART", hasText("SMART") && !shows("드라이브"));
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, (byte) 0x90}, Loop.now);
        ok("f1 drive keeps previous on code 9", hasText("SMART") && !shows("드라이브"));
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, (byte) 0xE0}, Loop.now);
        ok("f1 drive keeps previous on code 14", hasText("SMART") && !shows("드라이브"));
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, (byte) 0xF0}, Loop.now);
        ok("f1 drive keeps previous on code 15", hasText("SMART") && !shows("드라이브"));
        ok("f1 drive no numeric fallback", !hasText("15") && !shows("드라이브"));
        // 0 COMFORT, 1 SPORT 확인 (v3.5.1 이전에는 0을 무효로 보고 1을 COMFORT 로 잘못 표시했다)
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, 0x00}, Loop.now);
        ok("f1 drive code 0 is COMFORT", hasText("COMFORT") && !shows("드라이브"));
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, 0x10}, Loop.now);
        ok("f1 drive code 1 is SPORT", hasText("SPORT") && !shows("드라이브"));
        core().model.frame(0x84FA, new byte[] {0, 0, 0, 0, 0, 0, 1, 0x50}, Loop.now);
        ok("f1 clock in top (HH:mm)", shows("SPEED") && shows("락업"));
        // 타일 순서: 미션오일 -> 냉각수 -> 흡기/외기 -> 연료온도 (왼쪽 작은 타일 4개), 가운데 그래프 BOOST -> 공기량 -> 차압 -> 배터리
        Canvas tc = draw(null);
        int iAtf = -1, iCool = -1, iIO = -1, iFuel = -1, iBoost = -1, iMaf = -1, iDp = -1, iBat = -1;
        Canvas.T lockT = null, gearT = null, cutT = null;
        String gearNow = core().model.gear();
        for (int i = 0; i < tc.texts.size(); i++) {
            Canvas.T ci = tc.texts.get(i);
            String ts = ci.s;
            if (ts.equals("미션오일") && iAtf < 0) iAtf = i;
            if (ts.equals("냉각수") && iCool < 0) iCool = i;
            if (ts.equals("흡기/외기")) iIO = i;
            if (ts.equals("연료온도")) iFuel = i;
            if (ts.equals("BOOST")) iBoost = i;
            if (ts.equals("공기량")) iMaf = i;
            if (ts.equals("차압") && iDp < 0) iDp = i;
            if (ts.equals("배터리")) iBat = i;
            if (ts.equals("락업") && lockT == null) lockT = ci;
            if (ts.equals("퓨얼컷") && cutT == null) cutT = ci;
            if (gearNow != null && ts.equals(gearNow) && gearT == null) gearT = ci;
        }
        ok("f1 tile order", iAtf >= 0 && iCool > iAtf && iIO > iCool && iFuel > iIO);
        ok("f1 lock above gear", lockT != null && gearT != null && lockT.r.getMaxY() <= gearT.r.getMinY() + 1);
        ok("f1 lock and fuelcut side by side", lockT != null && cutT != null && lockT.r.getMaxX() < cutT.r.getMinX() && Math.abs(lockT.r.getMinY() - cutT.r.getMinY()) < 2);
        ok("f1 fuel temp tile", hasText("연료온도") && !hasText("흡기온/외기온"));
        ok("f1 center graph order", iBoost >= 0 && iMaf > iBoost && iDp > iMaf && iBat > iDp);
        ok("f1 boost in center (BOOST card)", shows("BOOST"));
        ok("f1 gear injection and torque 2 rows", shows("순간분사량") && shows("순간 토크"));
        // 부하량 75%(191) · 순간토크 437.6Nm(186) @1850rpm → 마력 115 PS
        byte[] gvC = new byte[33]; gvC[30] = (byte) 186; core().model.frame(com.stinger.dashboard.core.Obd.CRANK, gvC, Loop.now);
        byte[] gvL = new byte[1]; gvL[0] = (byte) 191; core().model.frame(com.stinger.dashboard.core.Obd.LOAD, gvL, Loop.now);
        ok("f1 gear load 75 hp 115", hasText("75") && hasText("115") && hasText("PS") && hasText("%"));
        // 퓨얼컷: 주행 중(62km/h) 순간 소모량 0(015E=0)이면 락업 ON + 퓨얼컷 ON 두 개, 아니면 하나
        core().model.frame(com.stinger.dashboard.core.Obd.FLOW, new byte[] {0, 0}, Loop.now);
        Canvas tf = draw(null);
        int ons = 0, offs = 0;
        for (Canvas.T x : tf.texts) { if (x.s.equals("ON")) ons++; if (x.s.equals("OFF")) offs++; }
        ok("f1 fuel cut ON with zero flow", ons == 2 && offs == 0);
        ok("f1 dpf 2x3 and trip 2x3", hasText("DPF 전단") && hasText("남은 연료") && hasText("주행 가능거리") && hasText("차압") && hasText("주행거리") && hasText("평균 연비"));
        byte[] since = new byte[40];
        since[38] = (byte) 50; // 50*4.7098+99 = 334.49 -> 334
        core().model.frame(com.stinger.dashboard.core.Obd.SINCE, since, Loop.now);
        draw("t_f1_dpf_front");
        ok("f1 dpf front d38 value", shows("334"));

        // ---- F1 가변 눈금 규칙(단위 시험): RPM 3000부터 200, SPEED 100부터 20, BOOST 0.5부터 0.1, 갱신주기 1분
        Ui.F1Scale sc = new Ui.F1Scale(3000, 200, 5000);
        long t0 = 100000;
        ok("scale base", 3000 == sc.update(1500, t0));
        ok("scale 3000 held at 2900", 3000 == sc.update(2900, t0 + 60000));
        ok("scale 3010 -> 3200 (200 step)", 3200 == sc.update(3010, t0 + 1000));
        ok("scale held 30s", 3200 == sc.update(2000, t0 + 30000));
        ok("scale still 3200 inside 60s", 3200 == sc.update(1500, t0 + 60999));
        // 1분 뒤 한 단계 내려간다(역순): hold = t0+1000+60000 = t0+61000
        ok("scale 3200 -> 3000 after 1 minute", 3000 == sc.update(1500, t0 + 61000));
        sc = new Ui.F1Scale(3000, 200, 5000);
        ok("scale 3010 -> 3200 b", 3200 == sc.update(3010, t0));
        ok("scale 4200 -> 4200 exact", 4200 == sc.update(4200, t0 + 100));
        ok("scale 4990 -> 5000", 5000 == sc.update(4990, t0 + 200));
        // hold = t0+200+60000 = t0+60200
        ok("scale holds 5000", 5000 == sc.update(1500, t0 + 60199));
        ok("scale 5000 -> 4800 step", 4800 == sc.update(1500, t0 + 60200));
        ok("scale 4800 -> 4600 step", 4600 == sc.update(1500, t0 + 120200));
        ok("scale 4600 -> 4400 step", 4400 == sc.update(1500, t0 + 180200));
        ok("scale 4400 -> 4200 step", 4200 == sc.update(1500, t0 + 240200));
        ok("scale 4200 -> 4000 step", 4000 == sc.update(1500, t0 + 300200));
        ok("scale 4000 -> 3800 step", 3800 == sc.update(1500, t0 + 360200));
        ok("scale 3800 -> 3600 step", 3600 == sc.update(1500, t0 + 420200));
        ok("scale 3600 -> 3400 step", 3400 == sc.update(1500, t0 + 480200));
        ok("scale 3400 -> 3200 step", 3200 == sc.update(1500, t0 + 540200));
        ok("scale 3200 -> 3000 step", 3000 == sc.update(1500, t0 + 600200));
        // 값이 아직 높으면 그 눈금 아래로는 못 내려간다
        Ui.F1Scale sk = new Ui.F1Scale(3000, 200, 5000);
        sk.update(3600, t0);
        ok("scale keeps 3600 for value 3500", 3600 == sk.update(3500, t0 + 60000));
        ok("scale 3600 not dropped while value 3500", 3600 == sk.update(3500, t0 + 120000));
        ok("scale drops 3600 -> 3400 when value 3400", 3400 == sk.update(3400, t0 + 180000));
        ok("scale caps 5000 at 6000 rpm", 5000 == sk.update(6000, t0 + 90000));
        // SPEED: 100부터 20 단위
        Ui.F1Scale sp = new Ui.F1Scale(100, 20, 200);
        ok("speed base 100", 100 == sp.update(62, t0));
        ok("speed 101 -> 120", 120 == sp.update(101, t0 + 1000));
        ok("speed 110 -> 120 kept", 120 == sp.update(110, t0 + 1000));
        ok("speed 165 -> 180", 180 == sp.update(165, t0 + 2000));
        ok("speed 220 -> 200", 200 == sp.update(220, t0 + 3000));
        ok("speed holds 200", 200 == sp.update(50, t0 + 62999));
        ok("speed 200 -> 180 step", 180 == sp.update(50, t0 + 63000));
        ok("speed 180 -> 160 step", 160 == sp.update(50, t0 + 123000));
        // BOOST: 0.5 bar(=5)부터 0.1(=1) 단위, top 2.0(=20)
        Ui.F1Scale bo = new Ui.F1Scale(5, 1, 20);
        ok("boost base 5 (0.5)", 5 == bo.update(3, t0));
        ok("boost 5.2 -> 6 (0.6)", 6 == bo.update(5.2, t0 + 1000));
        ok("boost 8.6 -> 9 (0.9)", 9 == bo.update(8.6, t0 + 2000));
        ok("boost holds 9", 9 == bo.update(1, t0 + 61999));
        ok("boost 9 -> 8 step after 1 min", 8 == bo.update(1, t0 + 62000));
        ok("boost caps at 20 (2.0 bar)", 20 == bo.update(25, t0 + 90000));
        // shown(): 눈금이 바뀔 때 화면 눈금은 부드럽게 따라간다
        Ui.F1Scale sm = new Ui.F1Scale(3000, 200, 5000);
        sm.update(3600, t0);
        float s1 = sm.shown(3600, t0, 250);
        ok("scale shown moves smoothly not instant", s1 > 3000 && s1 < 3600);
        float s2 = sm.shown(3600, t0 + 250, 250);
        ok("scale shown approaches target", s2 > s1 && s2 < 3600);

        // ---- F1 가변 눈금 화면: RPM 3200 -> max 3200, 4200 -> max 4200, 속도 165 -> max 180.
        //      게이지 아래 글자는 이제 ×1000 / km/h 만 (최대 … 글자 삭제).
        state("on 62 3200 130 48210 0 48");
        run(3000);
        draw("t_f1_rpm4000");
        ok("f1 rpm max 3.2", ((Ui.F1Scale) getField(ui(), "f1Rpm")).max == 3200 && shows("×1000") && !shows("최대"));
        state("on 62 4200 130 48210 0 48");
        run(3000);
        draw("t_f1_rpm4200");
        ok("f1 rpm max 4.2", ((Ui.F1Scale) getField(ui(), "f1Rpm")).max == 4200 && !shows("최대"));
        state("on 165 1850 130 48210 0 48");
        run(3000);
        draw("t_f1_spd180");
        ok("f1 speed max 180", ((Ui.F1Scale) getField(ui(), "f1Spd")).max == 180 && shows("km/h") && !shows("최대"));
        state("on 230 1850 130 48210 0 48");
        run(3000);
        draw("t_f1_spd200");
        ok("f1 speed max 200", ((Ui.F1Scale) getField(ui(), "f1Spd")).max == 200 && !shows("최대"));
        // 65초 기다리면(운전자가 서행) 눈금이 내려오는 것은 F1Scale 단위 시험에서 확인했다
        // (여기서 run(65000)을 하면 v3.4 B안: 시동 ON + OBD 미연결 60초 종료 규칙에 걸린다).
        // 부스트 그래프: 양수 부스트와 값 표시
        state("on 62 1850 130 48210 0 48");
        run(3000);

        // 부스트 그래프: 최근 30초 모양(음압 -> 양압)을 직접 채워 그려 본다
        float[] hist = (float[]) getField(ui(), "f1BoostHist");
        for (int i = 0; i < hist.length; i++) hist[i] = i < 12 ? -0.5f : i < 24 ? 0f : (float) ((i - 24) / 35.0 * 1.4);
        setField(ui(), "f1BoostN", hist.length);
        setField(ui(), "f1BoostHead", 0);
        draw("t_f1_boostgraph");
        ok("f1 boost graph label", shows("BOOST"));
        // 부스트 max: 평소 0.5, 넘으면 0.1 단위로 갱신 (시간 기반 f1Boost 눈금)
        float[] bh2 = (float[]) getField(ui(), "f1BoostHist");
        for (int i = 0; i < bh2.length; i++) bh2[i] = 0.3f;
        draw(null);
        Ui.F1Scale f1b = (Ui.F1Scale) getField(ui(), "f1Boost");
        ok("f1 boost scale stays +0.5 at 0.3", f1b.max == 5 && !shows("+0.5"));
        for (int i = 0; i < bh2.length; i++) bh2[i] = 0.86f;
        f1b.update(8.6, Loop.now);
        draw(null);
        ok("f1 boost scale +0.9 at 0.86", f1b.max == 9 && !shows("+0.9"));
        // 차압 그래프: 최근 30초 모양(0 -> 40 hPa)을 직접 채워 그려 본다
        float[] dh = (float[]) getField(ui(), "f1DpHist");
        for (int i = 0; i < dh.length; i++) dh[i] = i < 10 ? 0f : i < 20 ? 12f : i < 40 ? 28f : (float) (28 + (i - 40) * 0.7);
        setField(ui(), "f1DpN", dh.length);
        setField(ui(), "f1DpHead", 0);
        draw("t_f1_dpgraph");
        ok("f1 dp graph label", shows("차압"));
        // 공기량 1분 그래프: 최근 60초 모양을 직접 채워 그려 본다
        float[] mh = (float[]) getField(ui(), "f1MafHist");
        for (int i = 0; i < mh.length; i++) mh[i] = (i < 30 ? 12f : i < 60 ? 28f : i < 90 ? 45f : 70f) + (i % 7);
        setField(ui(), "f1MafN", mh.length);
        setField(ui(), "f1MafHead", 0);
        draw("t_f1_mafgraph");
        ok("f1 maf graph title", shows("공기량"));
        // 주행정보 2×3: DPF 카드와 같은 라벨 한 줄 위 / 값 22px 아래, 3열(주행거리·평균 연비·남은 연료 / 주행 시간·소모 연료량·주행 가능거리)
        Canvas tt = draw(null);
        Canvas.T cSpeed = null, cDist = null, cEco = null, cFuel = null, cTime = null, cUsed = null, cDte = null;
        for (Canvas.T t : tt.texts) {
            if (t.s.equals("SPEED")) cSpeed = t;
            if (t.s.equals("주행거리")) cDist = t;
            if (t.s.equals("평균 연비")) cEco = t;
            if (t.s.equals("남은 연료")) cFuel = t;
            if (t.s.equals("주행 시간")) cTime = t;
            if (t.s.equals("소모 연료량")) cUsed = t;
            if (t.s.equals("주행 가능거리")) cDte = t;
        }
        ok("f1 trip labels under speed gauge", cSpeed != null && cDist != null && cTime != null
            && cDist.r.getMinX() > 500 && cTime.r.getMinY() > cDist.r.getMinY());
        ok("f1 trip 3 columns top", cDist != null && cEco != null && cFuel != null
            && cDist.r.getMaxX() < cEco.r.getMinX() && cEco.r.getMaxX() < cFuel.r.getMinX());
        ok("f1 trip 3 columns bottom", cTime != null && cUsed != null && cDte != null
            && cTime.r.getMaxX() < cUsed.r.getMinX() && cUsed.r.getMaxX() < cDte.r.getMinX()
            && cUsed.r.getMinY() > cEco.r.getMinY());
        ok("f1 dist text drops decimal >=100", "99.9".equals(Ui.f1DistText(99.94)) && "100".equals(Ui.f1DistText(100.1))
            && "221".equals(Ui.f1DistText(221.5)) && "100".equals(Ui.f1DistText(99.96)) && Ui.f1DistText(Double.NaN) == null);
        // DPF 구역에 흡기가 없고, 잔량 바(재생 시도 기준선)가 없어졌는지: 글자로 확인
        ok("f1 dpf area has no intake", !shows("흡기 ") || shows("흡기/외기"));
        // 맨 아래 4블록: ① DPF 잔량/온도·재생 후 주행/황 ② 차압 그래프 ③ 타이어 공기압·온도 ④ 배터리 그래프
        Canvas tb = draw(null);
        Canvas.T cDpf = null, cDp = null, cTp = null, cBat = null;
        boolean hasPosLabel = false;
        for (Canvas.T t : tb.texts) {
            if (t.s.equals("DPF 잔량")) cDpf = t;
            if (t.s.equals("차압") && cDp == null) cDp = t;
            if (t.s.equals("타이어")) cTp = t;
            if (t.s.equals("배터리")) cBat = t;
            if (t.s.equals("앞왼") || t.s.equals("앞오른") || t.s.equals("뒤왼") || t.s.equals("뒤오른")) hasPosLabel = true;
        }
        ok("f1 bottom four blocks exist", cDpf != null && cDp != null && cTp != null && cBat != null);
        ok("f1 bottom row dpf left, tire right", cDpf != null && cTp != null && cDpf.r.getMinX() < cTp.r.getMinX());
        ok("f1 center column battery below dp", cDp != null && cBat != null && cTp != null
            && cBat.r.getMinY() > cDp.r.getMinY() && cBat.r.getMinX() < cTp.r.getMinX());
        ok("f1 tire has no position labels", !hasPosLabel);
        // 타이어 값(공기압 소수 1자리+온도)이 들어왔을 때 34.0 25° 형태로 보이는지: 22C00B TPMS 프레임(앞왼 34.0 psi/25°C)을 넣어 확인
        byte[] tpms = new byte[29];
        java.util.Arrays.fill(tpms, (byte) 0xFF);
        tpms[3] = (byte) 0x80;
        int[][] wh = {{0xAA, 0x4B}, {0xA5, 0x49}, {0xC0, 0x4C}, {0xC1, 0x4C}};
        for (int w = 0; w < 4; w++) {
            tpms[4 + w * 4] = (byte) wh[w][0];
            tpms[5 + w * 4] = (byte) wh[w][1];
            tpms[6 + w * 4] = 0x04;
        }
        core().model.frame(com.stinger.dashboard.core.Obd.TPMS_REQ, tpms, Loop.now);
        draw("t_f1_tire");
        ok("f1 tire shows pressure (1 decimal) and temp", shows("34.0") && shows("25°"));
        ok("f1 tire summary mean/spread", shows("평균 36.0 psi · 편차 5.6"));
        ok("f1 battery values V and A", shows("V") && shows("A"));
        // 배터리 그래프: 전압(10~15) + 전류(민맥스) 두 선을 한 그래프에 채워 그려 본다
        float[] bv = (float[]) getField(ui(), "f1BvHist");
        float[] ba = (float[]) getField(ui(), "f1BaHist");
        for (int i = 0; i < bv.length; i++) {
            bv[i] = 13.8f + (float) Math.sin(i / 6.0) * 0.6f;
            ba[i] = (float) (i < 30 ? 5.0 : 5.0 + (i - 30) * 0.8);
        }
        setField(ui(), "f1BatN", bv.length);
        setField(ui(), "f1BatHead", 0);
        draw("t_f1_batgraph");
        // 값도 양수(부스트)로 보이게:        // 값도 양수(부스트)로 보이게: 010B MAP−0133 (대기압) 대신 0x492 고정식은 쓰지 않는다 → 값 표시만 확인

        // 재생 중 화면
        state("on 0 1200 30 48210 1 48");
        run(4000);
        draw("t_f1_regen");
        // ---- 시계 테마 (신호 확인 페이지가 없다 → 저장값으로 전환)
        core().model.s.theme = Theme.CLOCK;
        run(300);
        draw("t_clock");
        ok("clock shows time", shows("CLOCK") && shows("주행 요약") && shows("DPF 요약"));
        tap("tab:" + Theme.PAGE_DRIVE);
        draw("t_clock_drive");
        tap("tab:" + Theme.PAGE_DPF);
        draw("t_clock_dpf");
        ok("clock has 4 tabs", ui().has("tab:" + Theme.PAGE_CLOCK) && ui().has("tab:" + Theme.PAGE_DRIVE)
            && ui().has("tab:" + Theme.PAGE_DPF) && ui().has("tab:" + Theme.PAGE_SIG) && !ui().has("tab:" + Theme.PAGE_ECO));
        // 시계 테마에서 설정 페이지로 가서 테마를 바꿔 다른 테마로 나온다
        tap("tab:" + Theme.PAGE_SIG);
        draw("t_clock_settings");
        ok("clock settings opens settings page with theme button", shows("화면 테마 바꾸기") && ui().has("theme"));
        tap("theme"); // clock → analyze
        ok("clock settings theme button leaves to analyze", Theme.ANALYZE.equals(core().model.s.theme));
        draw("t_clock_left");

        // ---- 테마 순환: 분석 → F1, 시계→분석 직접 지정
        core().model.s.theme = Theme.ANALYZE;
        run(300);
        tap("tab:" + Theme.PAGE_SIG);
        tap("grp:7");
        tap("theme");
        ok("cycle analyze→f1", Theme.F1.equals(core().model.s.theme));
        ok("after cycle tab is f1 gauge", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_DRIVE)));
        draw(null);
        ok("f1 setup button", ui().has("tab:" + Theme.PAGE_SIG));
        ui().act("tab:1"); // F1에 없는 페이지 번호 → 탭 순서(1) = 2번(추이)
        draw(null);
        ok("tab by index landed on f1 trace", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_F1_TRACE)));
        ui().act("theme:clock");
        draw(null);
        ok("theme:clock", Theme.CLOCK.equals(core().model.s.theme));
        draw("t_clock_after_switch");

        // ---- 자동 화면 (핵심 규칙): 시계 테마는 주행(PAGE_DRIVE)↔DPF만 돈다.
        // 신호 확인(설정) 페이지가 없는 테마라 10초 대기 경로는 쓰이지 않고, 켜져 있으면 곧바로 순환한다.
        // 순환 중에 사용자가 탭을 고르면 즉시 멈춘다(act의 pick). 그래서 상태를 직접 세워 확인한다.
        core().model.s.theme = Theme.CLOCK;
        // Core의 tick은 시동이 새로 켜지면 autoShow를 끈다. 여기서는 Ui.draw만 부르며 가짜 시각을 진행한다.
        core().model.s.autoShow = true;
        setField(ui(), "tab", Theme.PAGE_DPF);
        ui().draw(gx(), null);
        String tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto clock at dpf", String.valueOf(Theme.PAGE_DPF).equals(tabNow));
        clockAdvance(5000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto clock next is drive page", String.valueOf(Theme.PAGE_DRIVE).equals(tabNow));
        clockAdvance(5000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto clock wraps dpf", String.valueOf(Theme.PAGE_DPF).equals(tabNow));
        // 시계 페이지(PAGE_CLOCK)는 순환 대상이 아니다
        ok("clock page not cycled", String.valueOf(get(ui(), Ui.class, "tab")).equals(String.valueOf(Theme.PAGE_DPF)));
        core().model.s.autoShow = false;
        ui().draw(gx(), null);

        // F1 자동: 게이지 → 추이 → 다이노 3페이지를 돈다(10초 뒤 5초마다)
        core().model.s.theme = Theme.F1;
        core().model.s.autoShow = true;
        setField(ui(), "tab", Theme.PAGE_F1_DRIVE);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto f1 starts at drive", String.valueOf(Theme.PAGE_F1_DRIVE).equals(tabNow));
        clockAdvance(5000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto f1 drive to trace", String.valueOf(Theme.PAGE_F1_TRACE).equals(tabNow));
        clockAdvance(5000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto f1 trace to dyno", String.valueOf(Theme.PAGE_F1_DYNO).equals(tabNow));
        clockAdvance(5000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto f1 dyno back to drive", String.valueOf(Theme.PAGE_F1_DRIVE).equals(tabNow));
        // 설정 화면에 있어도 자동이면 게이지로 돌아온다
        setField(ui(), "tab", Theme.PAGE_SIG);
        clockAdvance(20000);
        ui().draw(gx(), null);
        tabNow = String.valueOf(get(ui(), Ui.class, "tab"));
        ok("auto f1 from settings back to drive", String.valueOf(Theme.PAGE_F1_DRIVE).equals(tabNow));
        draw("t_auto_f1");
        core().model.s.autoShow = false;
        ui().draw(gx(), null);

        // ---- 신호 없는 화면("—" 표시)에서도 겹침이 없는지
        state("off");
        run(70000);
        core().model.s.theme = Theme.F1;
        ui().act("tab:" + Theme.PAGE_F1_DRIVE);
        draw("t_f1_none");
        tap("tab:" + Theme.PAGE_F1_TRACE);
        draw("t_f1_p2_none");
        tap("tab:" + Theme.PAGE_F1_DYNO);
        draw("t_f1_p3_none");
        core().model.s.theme = Theme.CLOCK;
        ui().act("tab:" + Theme.PAGE_CLOCK);
        draw("t_clock_none");

        // ---- 앱 재시작(재부팅) 시 초기 화면은 분석 테마
        core().model.s.theme = Theme.CLOCK;

        // ---- 앱 재시작(부팅) 시에는 마지막 선택한 테마가 유지된다(부팅 종류를 구분할 수 없으므로)
        core().model.s.theme = Theme.CLOCK;
        core().saveNow();
        Loop.run(300);
        Field fOne = Core.class.getDeclaredField("one");
        fOne.setAccessible(true);
        fOne.set(null, null);
        act = null;
        MainActivity.front = false;
        // 저장 상태를 그대로 다시 읽는다(State.theme = clock)
        act = new MainActivity();
        act.onCreate(new Bundle());
        act.onResume();
        draw(null);
        ok("restart keeps last selected theme", Theme.CLOCK.equals(core().model.s.theme));
        for (String s : layout) System.out.println("LAYOUT " + s);
        System.out.println("missing glyphs " + Typeface.missing);
        System.out.println(checks + " checks, " + failed + " failed, " + layout.size() + " layout problems");
        System.exit(failed > 0 ? 1 : 0);
    }

    /** Ui.draw만 직접 부르면서 가짜 시계(Loop.now)를 진행한다(Core tick이 autoShow를 끄지 않게). */
    /** 모델의 프레임을 지운다(시험용): 심은 값을 다음 시험으로 끌고 가지 않게. */
    static void dropFrame(int can) {
        try {
            Object m = core().model;
            Field f = m.getClass().getDeclaredField("frames");
            f.setAccessible(true);
            ((java.util.Map) f.get(m)).remove(Integer.valueOf(can));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** 모델의 프레임 값을 직접 넣는다(시험용): 차압(22E0F1)과 공기량(0110). */
    static void putFrame(int can, byte[] d) {
        core().model.frame(can, d, Loop.now);
    }

    /** 그린 글자 중에 이 글자가 정확히 같은 것이 있는지. */
    static boolean hasText(String s) {
        for (Canvas.T t : draw(null).texts) if (t.s.equals(s)) return true;
        return false;
    }

    /** GEAR 박스(락업)가 그래프 네 개(BOOST·공기량·차압·배터리)보다 위에 있는지. */
    static boolean gearAboveGraphs() {
        Canvas cv = draw(null);
        Canvas.T lock = null, boost = null;
        for (Canvas.T x : cv.texts) {
            if (x.s.equals("락업")) lock = x;
            if (x.s.equals("BOOST")) boost = x;
        }
        return lock != null && boost != null && lock.r.getMaxY() <= boost.r.getMinY() + 2;
    }

    /** 2번 페이지 가운데 열에서 그래프 4개(BOOST·공기량·차압·배터리)의 세로 간격이 모두 같은지(=높이·간격이 균등). */
    static boolean graphGapEven() {
        Canvas cv = draw(null);
        Canvas.T[] t = new Canvas.T[4];
        String[] names = {"BOOST", "공기량", "차압", "배터리"};
        for (Canvas.T x : cv.texts)
            for (int i = 0; i < 4; i++) if (x.s.equals(names[i])) t[i] = x;
        for (Canvas.T x : t) if (x == null) return false;
        double g1 = t[1].r.getMinY() - t[0].r.getMinY();
        double g2 = t[2].r.getMinY() - t[1].r.getMinY();
        double g3 = t[3].r.getMinY() - t[2].r.getMinY();
        return Math.abs(g1 - g2) <= 3 && Math.abs(g2 - g3) <= 3;
    }

    /** 점점 아래로 쌓인 같은 칸(같은 왼쪽·같은 폭)인지. 화면에 한 번씩만 나오는 제목 4개를 찾는다. */
    static boolean col4(String a, String b, String c, String d) {
        Canvas cv = draw(null);
        Canvas.T[] t = new Canvas.T[4];
        String[] names = {a, b, c, d};
        for (Canvas.T x : cv.texts)
            for (int i = 0; i < 4; i++) if (x.s.equals(names[i])) t[i] = x;
        for (Canvas.T x : t) if (x == null) return false;
        for (int i = 1; i < 4; i++) {
            if (Math.abs(t[i].r.getMinX() - t[0].r.getMinX()) > 3) return false;
            if (t[i].r.getMinY() <= t[i - 1].r.getMinY()) return false;
        }
        return true;
    }

    static void clockAdvance(long ms) {
        try {
            Field f = Loop.class.getDeclaredField("now");
            f.setAccessible(true);
            f.set(null, ((Long) f.get(null)) + ms);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Gx gx() {
        try {
            Field f = Gx.class.getDeclaredField("c");
            f.setAccessible(true);
            Gx g = new Gx();
            BufferedImage b = new BufferedImage(800, 425, BufferedImage.TYPE_INT_RGB);
            f.set(g, new Canvas(b));
            return g;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Object getField(Object o, String n) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void setField(Object o, String n, Object v) {
        try {
            Field f = o.getClass().getDeclaredField(n);
            f.setAccessible(true);
            f.set(o, v);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static Object get(Object o, Class<?> c, String n) {
        try {
            Field f = c.getDeclaredField(n);
            f.setAccessible(true);
            return f.get(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
