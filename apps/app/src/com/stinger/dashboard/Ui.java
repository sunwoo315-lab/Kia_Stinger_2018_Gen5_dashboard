package com.stinger.dashboard;

import android.content.Intent;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import com.stinger.dashboard.core.AutoShow;
import com.stinger.dashboard.core.Cfg;
import com.stinger.dashboard.core.Dyno;
import com.stinger.dashboard.core.Fmt;
import com.stinger.dashboard.core.Item;
import com.stinger.dashboard.core.Items;
import com.stinger.dashboard.core.Model;
import com.stinger.dashboard.core.Obd;
import com.stinger.dashboard.core.RpmTone;
import com.stinger.dashboard.core.Src;
import com.stinger.dashboard.core.Theme;
import com.stinger.dashboard.core.UiFx;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 다섯 화면과 값 수정, 숫자판. 배치는 ui-mockup.html을 따른다(800×480에서 상태표시줄 55를 뺀 800×425).
 * 그릴 때마다 누를 수 있는 자리를 새로 모으고, 누르면 그 자리의 이름으로 act()를 부른다.
 */
final class Ui {
    static final int W = 800, H = 425;
    private static final int DRIVE = 0, DPF = 1, ECO = 2, TYRE = 3, SIG = 4;
    /** 신호 확인 화면 안의 그룹 번호(주행·연료·DPF·타이어·배터리·기타·엔진·연결) + 8번째 설정. 탭 번호와 다르다. */
    private static final int LINK = 6, SET = 7;
    private static final int[] TAB_W = {106, 206, 112, 188, 188};
    private static final String[] TAB = {"주행", "DPF", "에코", "타이어·배터리", "신호 확인"};
    private static final int ON = 1, OFF = 2, GO = 4, BOLD = 8, BIG = 16;
    private static final String NO_ENGINE = "내비가 엔진 신호를 보내지 않아 OBD 어댑터가 필요합니다 (신호 확인 → 연결)";
    private static final String VERSION = "3.5.8";

    private final Core core;
    private final Model m;
    private final View view;
    private Gx g;
    private String press;

    private int tab, grp;
    private Edit ed;
    private Pad pad;
    private boolean obdView;
    private String saved = "", note = "";
    private double rpmBar, boostBar, rpmGhost, boostGhost;
    /** 막대를 부드럽게 움직일 때 쓰는 지난 그리기 시각(ms). 4fps처럼 간격이 바뀌어도 같은 속도를 유지한다. */
    private long barAt;
    private final AutoShow auto = new AutoShow();
    /** F1 다이노 표시 단위: 마력 PS(false)/HP(true), 토크 Nm(false)/kgf·m(true). 마력·토크 글자를 누르면 바뀐다. */
    private boolean f1DynoHp, f1DynoTorqueKgf;
    private final RpmTone tone = new RpmTone();

    private static final class Hit {
        final RectF r;
        final String a;

        Hit(RectF r, String a) {
            this.r = r;
            this.a = a;
        }
    }

    private final ArrayList<Hit> hits = new ArrayList<Hit>();

    /** 고치는 중인 항목. left, km, start는 저장할 때만 반영한다. */
    private static final class Edit {
        Item i;
        Cfg c;
        boolean back;
        double left = Double.NaN, start = Double.NaN;
        int km = -1;
    }

    private static final class Pad {
        String f, s;
        /** fresh: 첫 숫자가 원래 값을 지우고 새로 쓴다. neg: 그 전에 부호 단추로 −를 골랐다. */
        boolean fresh = true, neg;
        int tab;
    }

    Ui(Core core, View view) {
        this.core = core;
        this.view = view;
        m = core.model;
    }

    // ---- 누르기

    String hit(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).r.contains(x, y)) return hits.get(i).a;
        return null;
    }

    boolean has(String a) {
        for (Hit h : hits) if (h.a.equals(a)) return true;
        return false;
    }

    static boolean repeats(String a) {
        return a.startsWith("mul:") || a.startsWith("add:") || a.equals("d:b");
    }

    boolean back() {
        if (pad != null) {
            pad = null;
            return true;
        }
        if (ed != null) {
            act("cancel");
            return true;
        }
        if (obdView) {
            obdView = false;
            return true;
        }
        return false;
    }

    /** 지금 열려 있는 것. 달라지면 단추 자리가 통째로 바뀐 것이다. */
    int layer() {
        return (ed != null ? 1 : 0) + (pad != null ? 4 : 0) + (obdView ? 8 : 0);
    }

    /** 달리기 시작했거나 다른 화면으로 가면 고치던 것을 저장하지 않고 닫는다. */
    private void guard() {
        boolean can = m.parked();
        if (ed != null && ed.back && tab == SIG && !can) tab = drivePage();
        if (tab != SIG || !can) ed = null;
        if (tab != SIG || !can) obdView = false;
        if (pad != null && (!can || pad.tab != tab || ed == null && tab != ECO)) pad = null;
        if (tab != SIG) saved = "";
    }

    void act(String a) {
        guard();
        long aNow = SystemClock.elapsedRealtime();
        // 자동 화면이 도는 중에 사용자가 조작하면 즉시 자동을 끄고, 설정에서 세는 10초도 조작마다 다시 센다.
        // leave()보다 먼저 불러야 페이지를 고를 때 방금 켠 순환이 pick()에 꺼지지 않는다.
        if (auto.pick(aNow)) {
            m.s.autoShow = false;
            m.save = true;
            note = "자동 화면을 멈췄습니다";
        }
        int n = a.indexOf(':');
        String k = n < 0 ? a : a.substring(0, n), v = n < 0 ? "" : a.substring(n + 1);
        if (k.equals("tab")) {
            int t = Integer.parseInt(v);
            int idx = pageIndex(t);
            if (idx < 0) {
                // 이 테마에 없는 페이지 번호면 테마 안의 탭 순서(index)로 해석한다.
                int[] pg = pages();
                if (t >= 0 && t < pg.length) t = pg[t]; else return;
            }
            boolean start = auto.leave(tab, t, aNow, Theme.ANALYZE.equals(m.s.theme) ? SIG : -1);
            if (t != tab) saved = "";
            tab = t;
            // F1·시계 테마의 '설정'은 공통 화면의 설정 페이지(grp=SET)로 바로 연다
            if (t == Theme.PAGE_SIG && !Theme.ANALYZE.equals(m.s.theme)) grp = SET;
            if (start && !Theme.cycles(m.s.theme, tab)) tab = firstPage();
            return;
        }
        if (k.equals("grp")) {
            grp = Integer.parseInt(v);
            saved = note = "";
            return;
        }
        // 다이노 단위 전환은 표시만 바꾸므로 주행 중에도 누를 수 있다.
        if (k.equals("dyno")) {
            if ("hp".equals(v)) f1DynoHp = !f1DynoHp;
            else if ("kgf".equals(v)) f1DynoTorqueKgf = !f1DynoTorqueKgf;
            return;
        }
        if (!m.parked()) return;
        if (k.equals("obd")) {
            obdView = true;
            saved = note = "";
        } else if (k.equals("obdback")) {
            obdView = false;
        } else if (k.equals("obdscan")) {
            core.obd.startDiscovery();
        } else if (k.equals("obdforget")) {
            m.s.obdMac = "";
            m.s.obdUsb = "";
            m.save = true;
        } else if (k.equals("obddev")) {
            String id = v.toUpperCase(java.util.Locale.US);
            if (id.startsWith("USB:")) {
                m.s.obdUsb = id;
                m.s.obdMac = "";
            } else {
                m.s.obdMac = id;
                m.s.obdUsb = "";
            }
            m.save = true;
            core.obd.retry();
        } else if (k.equals("obdset")) {
            try {
                view.getContext().startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                note = "블루투스 설정을 열지 못했습니다";
            }
        } else if (k.equals("fuel")) {
            if (Theme.ANALYZE.equals(m.s.theme)) {
                tab = SIG;
                grp = 1;
                open("left");
                ed.back = true;
            }
        } else if (k.equals("open")) open(v);
        else if (k.equals("price")) pad("price", String.valueOf(m.s.price));
        else if (k.equals("ask")) {
            int c = core.askMissing();
            note = c == 0 ? "요청할 신호가 없거나 연결되지 않았습니다" : "신호 " + c + "종을 요청했습니다. 5초쯤 뒤 목록을 보세요";
        } else if (k.equals("export")) export();
        else if (k.equals("log")) {
            m.s.log = !m.s.log;
            m.save = true;
        } else if (k.equals("fx")) {
            m.s.uiFx = !m.s.uiFx;
            m.save = true;
            note = m.s.uiFx ? "UI 강화 효과를 켰습니다 (RPM·부스트·DPF 바와 숫자 강조)" : "UI 강화 효과를 껐습니다 (기본 화면)";
            saved = "";
        } else if (k.equals("autoshow")) {
            m.s.autoShow = !m.s.autoShow;
            m.save = true;
            auto.set(m.s.autoShow, aNow);
            note = m.s.autoShow ? "자동 화면을 켰습니다 — 설정을 나가거나 10초 뒤 5초마다 순환합니다" : "자동 화면을 껐습니다";
            saved = "";
        } else if (k.equals("theme")) {
            int cur = Theme.index(m.s.theme);
            String key = v.length() == 0 ? Theme.KEYS[(cur + 1) % Theme.KEYS.length] : Theme.KEYS[Theme.index(v)];
            String was = m.s.theme;
            m.s.theme = key;
            m.save = true;
            note = Theme.name(key) + "로 바꿨습니다 (" + join(Theme.tabs(key)) + ")";
            saved = "";
            // 테마를 바꾸면 새 테마의 첫 화면(분석=주행, F1=게이지, 시계=시계)을 보여 준다.
            if (!was.equals(key)) tab = firstPage();
            ed = null; pad = null; obdView = false; grp = 0;
        }
        else if (k.equals("pad")) openPad(v);
        else if (k.equals("padx")) pad = null;
        else if (k.equals("padok")) padDone();
        else if (k.equals("d")) digit(v);
        else if (ed != null) editAct(k, v);
    }

    private void export() {
        note = "복사하고 있습니다…";
        core.rec.export(new Recorder.Done() {
            @Override public void onDone(String s) {
                note = s;
                view.invalidate();
            }
        });
    }

    private void open(String id) {
        ed = new Edit();
        ed.i = Items.ALL.get(id);
        ed.c = m.cfg.get(id).copy();
        saved = "";
    }

    private int odo() {
        double o = m.shown("odo");
        return Double.isNaN(o) ? m.s.lastOdo : (int) Math.round(o);
    }

    private static double lim(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, Math.round(v * 1e5) / 1e5));
    }

    private void editAct(String k, String v) {
        Cfg c = ed.c, was = c.copy();
        if (k.equals("ok")) {
            c.ok = !c.ok;
            return;
        }
        if (k.equals("cancel")) {
            if (ed.back) tab = drivePage();
            ed = null;
            return;
        }
        if (k.equals("save")) {
            double odo = m.shown("odo");
            m.cfg.put(ed.i.id, c);
            if (ed.i.id.equals("odo")) m.odoEdited(odo);
            if (!Double.isNaN(ed.left)) m.setLeft(ed.left);
            if (!Double.isNaN(ed.start)) m.s.startG = ed.start;
            if (ed.km >= 0) m.setSince(ed.km);
            m.save = true;
            saved = ed.i.name;
            if (ed.back) tab = drivePage();
            ed = null;
            return;
        }
        if (k.equals("src")) c.use(ed.i, v);
        else if (k.equals("at")) c.at = Math.min(maxAt(c, ed.i.find(c.src)), Integer.parseInt(v));
        else if (k.equals("rd")) {
            c.rd = Integer.parseInt(v);
            c.at = Math.min(maxAt(c, ed.i.find(c.src)), c.at);
        } else if (k.equals("mul")) c.mul = lim(c.mul + Double.parseDouble(v), .001, 1000);
        else if (k.equals("add")) c.add = lim(c.add + Double.parseDouble(v), -1000, 1000);
        else if (k.equals("on")) c.on = Integer.parseInt(v);
        else if (k.equals("lev")) {
            Model.Val lv = m.calc(ed.i, c);
            if (!lv.ok) return;
            int r = lv.raw, p = Integer.parseInt(v);
            for (int j = 0; j < 4; j++) if (c.map[j] == r) c.map[j] = -1;
            c.map[p] = r;
        } else if (k.equals("reset")) {
            Cfg d = Cfg.def(ed.i);
            d.ok = c.ok;
            ed.c = c = d;
        } else if (k.equals("full")) {
            ed.left = Items.TANK;
            c.ok = false;
        }
        // 식이 바뀌면 다시 "확인 전"
        if (!c.same(was)) c.ok = false;
    }

    // ---- 숫자판

    private void pad(String f, String s) {
        pad = new Pad();
        pad.f = f;
        pad.s = s;
        pad.tab = tab;
    }

    private void openPad(String f) {
        String s = "";
        if (ed != null) {
            if (f.equals("mul")) s = plain(ed.c.mul);
            else if (f.equals("add")) s = plain(ed.c.add);
            else if (f.equals("km")) s = Double.isNaN(since()) ? "" : plain(Math.rint(since()));
            else if (f.equals("start")) s = Double.isNaN(start()) ? "" : plain(Math.rint(start() * 10) / 10);
            else if (f.equals("left")) s = Double.isNaN(left()) ? "" : plain(Math.rint(left() * 10) / 10);
            else return;
        } else return;
        pad(f, s);
    }

    private static String plain(double v) {
        return Fmt.num(v).replace('−', '-');
    }

    private double left() {
        return Double.isNaN(ed.left) ? m.shown("left") : ed.left;
    }

    private double start() {
        return Double.isNaN(ed.start) ? m.s.startG : ed.start;
    }

    private double since() {
        return ed != null && ed.km >= 0 ? ed.km : m.shown("km");
    }

    private double padValue() {
        try {
            return Double.parseDouble(pad.s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private boolean whole() {
        return pad.f.equals("km") || pad.f.equals("price");
    }

    private double padLo() {
        return pad.f.equals("mul") ? .001 : pad.f.equals("add") ? -1000 : pad.f.equals("price") ? 100 : 0;
    }

    private double padHi() {
        if (pad.f.equals("mul") || pad.f.equals("add")) return 1000;
        if (pad.f.equals("km")) return Math.min(9999, Math.max(0, m.s.lastOdo));
        if (pad.f.equals("start")) return 99;
        if (pad.f.equals("left")) return Items.TANK;
        if (pad.f.equals("price")) return 9999;
        return odo() < 0 ? 999999 : odo();
    }

    private boolean padOk() {
        double v = padValue();
        return v >= padLo() && v <= padHi();
    }

    private void digit(String v) {
        if (pad == null) return;
        String s = pad.s;
        if (v.equals("b")) {
            if (s.length() > 0) s = s.substring(0, s.length() - 1);
        } else if (v.equals("s")) {
            pad.neg = !s.startsWith("-");
            pad.s = pad.neg ? "-" + s : s.substring(1);
            return;
        } else {
            if (pad.fresh) s = pad.neg ? "-" : "";
            if (!(v.equals(".") && s.contains(".")) && s.length() < 9) s = (s.equals("0") || s.equals("-0")) && !v.equals(".") ? s.replace("0", v) : s + v;
        }
        pad.s = s;
        pad.fresh = false;
    }

    private void padDone() {
        if (pad == null || !padOk()) return;
        double v = whole() ? Math.round(padValue()) : padValue();
        String f = pad.f;
        pad = null;
        if (f.equals("price")) {
            m.s.price = (int) v;
            m.save = true;
        } else if (ed != null) {
            Cfg was = ed.c.copy();
            if (f.equals("mul")) ed.c.mul = v;
            else if (f.equals("add")) ed.c.add = v;
            else {
                if (f.equals("km")) ed.km = (int) v;
                else if (f.equals("start")) ed.start = v;
                else ed.left = v;
                ed.c.ok = false;
            }
            if (!ed.c.same(was)) ed.c.ok = false;
        }
    }

    // ---- 그리기

    private int[] pages() { return Theme.pages(m.s.theme); }
    private String[] tabNames() { return Theme.tabs(m.s.theme); }
    private int pageIndex(int page) { return Theme.indexOf(m.s.theme, page); }
    private boolean isF1() { return Theme.F1.equals(m.s.theme); }
    private boolean isClock() { return Theme.CLOCK.equals(m.s.theme); }
    /** 시계 테마의 '주행' 페이지는 시계(PAGE_CLOCK)다. F1은 게이지 주행(PAGE_F1_DRIVE). */
    private int drivePage() {
        String k = m.s.theme;
        return Theme.ANALYZE.equals(k) ? Theme.PAGE_DRIVE : (Theme.F1.equals(k) ? Theme.PAGE_F1_DRIVE : Theme.PAGE_CLOCK);
    }
    private boolean sigAvailable() { return pageIndex(Theme.PAGE_SIG) >= 0; }
    private int firstPage() { return drivePage(); }
    private static int autoFirstPage(String key) { return Theme.autoFirst(key); }
    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) { if (b.length() > 0) b.append(" · "); b.append(s); }
        return b.toString();
    }

    void draw(Gx gx, String pressed) {
        g = gx;
        press = pressed;
        // 테마가 바뀌면 현재 탭(페이지 종류)이 새 테마에 없으면 첫 페이지로, 있으면 그 페이지로 유지한다.
        int[] p = pages();
        boolean none = true;
        for (int x : p) if (x == tab) { none = false; break; }
        if (none) { tab = p[0]; ed = null; pad = null; obdView = false; saved = note = ""; }
        long now = SystemClock.elapsedRealtime();
        if (m.s.autoShow != auto.on()) auto.set(m.s.autoShow, now);
        guard();
        // 자동 화면: 테마별 순환. 분석 테마는 기존 주행→DPF→에코→타이어를 그대로 둔다(기존 시험 호환).
        boolean ana = Theme.ANALYZE.equals(m.s.theme);
        int nt = ana ? auto.tick(now, tab, SIG, ed != null || pad != null || obdView)
            : auto.tick(now, tab, -1, ed != null || pad != null || obdView, new AutoShow.Next() {
                @Override public int next(int page) { return Theme.nextAuto(m.s.theme, page); }
                @Override public boolean cycles(int page) { return Theme.cycles(m.s.theme, page); }
            }, autoFirstPage(m.s.theme));
        if (nt != tab) {
            if (ana && !AutoShow.cycle(nt)) nt = firstPage();
            tab = nt;
            saved = "";
            note = "";
            guard();
        }
        hits.clear();
        g.rect(0, 0, W, H, 0, Gx.BG);
        if (isF1()) {
            switch (tab) {
                case Theme.PAGE_F1_DRIVE: f1Drive(); break;
                case Theme.PAGE_F1_TRACE: f1Trace(); break;
                case Theme.PAGE_F1_DYNO: f1Dyno(); break;
                case Theme.PAGE_SIG: if (pad != null) padView(); else if (ed != null) edit(); else if (obdView) obdPage(); else signals(); break;
                default: tab = Theme.PAGE_F1_DRIVE; f1Drive(); break;
            }
        } else {
            switch (tab) {
                case Theme.PAGE_CLOCK: clock(); break;
                case Theme.PAGE_DRIVE: drive(); break;
                case Theme.PAGE_DPF: dpf(); break;
                case Theme.PAGE_ECO: if (pad != null) padView(); else eco(); break;
                case Theme.PAGE_TYRE: tyre(); break;
                case Theme.PAGE_SIG: if (pad != null) padView(); else if (ed != null) edit(); else if (obdView) obdPage(); else signals(); break;
                default: tab = firstPage(); break;
            }
        }
        tabs();
    }

    private void tabs() {
        if (isF1()) {
            // F1: 하단 탭바 없이 화면 전체를 쓴다. 게이지 화면 구석의 설정 버튼으로 신호 확인 화면을 연다.
            if (tab == Theme.PAGE_F1_DRIVE || tab == Theme.PAGE_F1_TRACE || tab == Theme.PAGE_F1_DYNO) {
                f1TabKeys();
            } else {
                f1SigTabs();
            }
            return;
        }
        g.rect(0, 373, W, 1, 0, Gx.LINE);
        boolean rg = m.shown("regen") > .5;
        String[] names = tabNames();
        int[] pg = pages();
        float x = 0, w = W / (float) Math.max(1, names.length);
        int ink = Gx.INK, dim = Gx.DIM, card = Gx.CARD, acc = Gx.ACCENT, warn = Gx.WARN;
        for (int i = 0; i < names.length; i++) {
            boolean on = pg[i] == tab;
            boolean alert = pg[i] == Theme.PAGE_DPF && rg;
            String s = alert ? "▲ DPF 재생 중" : names[i];
            if (("tab:" + pg[i]).equals(press)) g.rect(x, 374, w, 51, 0, card);
            if (on) g.rect(x, 373, w, 3, 0, acc);
            g.text(s, x + w / 2f, 407, 20, alert ? warn : on ? ink : dim, on || alert, Gx.CENTER, w - 10);
            hits.add(new Hit(new RectF(x, 373, x + w, 425), "tab:" + pg[i]));
            x += w;
        }
    }

    /** F1 게이지 화면: 탭바 없이 구석의 설정 단추만. 하단 시프트 라이트는 f1Drive가 그린다. */
    private void f1TabKeys() {
        // 오른쪽 위: 설정(신호 확인)으로. 정차 중이 아니어도 화면은 열되, 편집은 signals의 parked 가드가 막는다.
        float x = 660, y = 12, w = 124, h = 28;
        boolean down = spot(x, y, w, h, "tab:" + Theme.PAGE_SIG);
        g.rect(x, y, w, h, 14, down ? F1_EDGE : F1_PANEL);
        g.frame(x, y, w, h, 14, down ? F1_DIM : F1_EDGE);
        g.text("설정", x + w / 2, y + 19, 14, down ? F1_INK : F1_DIM, true, Gx.CENTER, w - 12);
    }

    /** F1에서 설정(신호 확인)을 열었을 때: 게이지로 돌아가는 버튼 + 신호 확인 탭. */
    private void f1SigTabs() {
        g.rect(0, 373, W, 1, 0, Gx.LINE);
        boolean rg = m.shown("regen") > .5;
        float w = W / 2f;
        boolean onSig = tab == Theme.PAGE_SIG;
        // 왼쪽: 게이지로(게이지 페이지로 돌아간다)
        if (("tab:" + Theme.PAGE_F1_DRIVE).equals(press)) g.rect(0, 374, w, 51, 0, Gx.CARD);
        g.text("← 게이지", w / 2f, 407, 20, Gx.DIM, false, Gx.CENTER, w - 10);
        hits.add(new Hit(new RectF(0, 373, w, 425), "tab:" + Theme.PAGE_F1_DRIVE));
        // 오른쪽: 설정(신호 확인)
        if (("tab:" + Theme.PAGE_SIG).equals(press)) g.rect(w, 374, w, 51, 0, Gx.CARD);
        if (onSig) g.rect(w, 373, w, 3, 0, Gx.ACCENT);
        g.text(rg ? "▲ DPF 재생 중" : "설정", w + w / 2f, 407, 20, rg ? Gx.WARN : Gx.INK, true, Gx.CENTER, w - 10);
        hits.add(new Hit(new RectF(w, 373, W, 425), "tab:" + Theme.PAGE_SIG));
    }
    private void lab(String s, float x, float y, int align) {
        g.text(s, x, y, 17, Gx.DIM, false, align, 420);
    }

    private int ink(String id) {
        return m.dim(id) ? Gx.DIM : Gx.INK;
    }

    private void tile(float x, float y, float w, float h, String label, String id, float size, float base) {
        tile(x, y, w, h, label, id, size, base, ink(id));
    }

    private void tile(float x, float y, float w, float h, String label, String id, float size, float base, int col) {
        g.rect(x, y, w, h, 6, Gx.PANEL);
        lab(label, x + 14, y + 26, Gx.LEFT);
        g.val(m.text(id), Items.ALL.get(id).unit, x + 14, y + base, size, 18, col, Gx.LEFT, w - 24);
    }

    /** 누를 수 있으면 자리를 등록하고 눌린 모양을 돌려준다. */
    private boolean spot(float x, float y, float w, float h, String a) {
        hits.add(new Hit(new RectF(x, y, x + w, y + h), a));
        return a.equals(press);
    }

    private void key(float x, float y, float w, float h, String a, String s, int f) {
        boolean off = (f & OFF) != 0, hot = (f & (ON | GO)) != 0 && !off, down = !off && spot(x, y, w, h, a);
        g.rect(x, y, w, h, 6, off ? Gx.BG : hot ? down ? Gx.FILL : Gx.INK : down ? Gx.EDGE : Gx.KEY);
        if (!hot) g.frame(x, y, w, h, 6, off ? Gx.LINE : Gx.EDGE);
        float size = (f & BIG) != 0 ? 28 : 18;
        g.text(s, x + w / 2, y + h / 2 + size * .36f, size, off ? Gx.MUTE : hot ? Gx.DARK : Gx.INK, hot || (f & BOLD) != 0, Gx.CENTER, w - 10);
    }

    /** 위에 작은 글자, 아래에 값이 있는 단추. */
    private void key2(float x, float y, float w, float h, String a, String small, String s, int f) {
        boolean off = (f & OFF) != 0, hot = (f & ON) != 0 && !off, down = !off && spot(x, y, w, h, a);
        g.rect(x, y, w, h, 6, off ? Gx.BG : hot ? Gx.INK : down ? Gx.EDGE : Gx.KEY);
        if (!hot) g.frame(x, y, w, h, 6, off ? Gx.LINE : Gx.EDGE);
        g.text(small, x + w / 2, y + 20, 15, off ? Gx.MUTE : hot ? 0xff55524c : Gx.DIM, false, Gx.CENTER, w - 6);
        g.text(s, x + w / 2, y + 42, 18, off ? Gx.MUTE : hot ? Gx.DARK : Gx.INK, hot, Gx.CENTER, w - 6);
    }

    /** 왼쪽에 이름, 오른쪽에 값이 있는 단추. */
    private void keyLR(float x, float y, float w, float h, String a, String l, String v, int f) {
        boolean off = (f & OFF) != 0, down = !off && spot(x, y, w, h, a);
        g.rect(x, y, w, h, 6, off ? Gx.BG : down ? Gx.EDGE : Gx.KEY);
        g.frame(x, y, w, h, 6, off ? Gx.LINE : Gx.EDGE);
        float n = g.text(v, x + w - 14, y + h / 2 + 6.5f, 18, off ? Gx.MUTE : Gx.INK, true, Gx.RIGHT, w * .5f);
        g.text(l, x + 14, y + h / 2 + 6, 17, off ? Gx.MUTE : Gx.DIM, false, Gx.LEFT, w - n - 38);
    }

    // ---- 주행

    private static int toneColor(int t, int calm) {
        return t == RpmTone.HOT ? Gx.ACCENT : t == RpmTone.WARM || t == RpmTone.UP ? Gx.WARN : t == RpmTone.DOWN ? Gx.VAC : calm;
    }

    private void drive() {
        double rpm = m.shown("rpm");
        boolean fx = m.s.uiFx;
        long now = SystemClock.elapsedRealtime();
        long dt = barAt <= 0 ? 100 : Math.max(30, Math.min(500, now - barAt));
        barAt = now;
        double norm = 100.0 / dt;               // 오름/내림 판정은 0.1초 기준으로 환산
        double aBar = 1 - Math.exp(-dt / 144.0);   // 0.1초에 .5만큼 따라가던 속도
        double aGhost = 1 - Math.exp(-dt / 786.0); // 0.1초에 .12만큼 따라가던 속도
        double oldRpm = rpmBar;
        rpmBar = Double.isNaN(rpm) ? 0 : rpmBar + (rpm - rpmBar) * aBar;
        double drpm = (rpmBar - oldRpm) * norm;
        rpmGhost += (rpmBar - rpmGhost) * aGhost;
        int rpmTrend = UiFx.trend(drpm, UiFx.RPM_STEP);
        double rpmRate = UiFx.rate(drpm, UiFx.RPM_FULL);
        double rpmHeat = fx ? UiFx.rpmHeat(rpm) : 0;
        int rt = fx ? tone.update(rpm, now) : RpmTone.NONE;
        g.rect(16, 12, 768, 22, 4, Gx.TRACK);
        float bw = (float) Math.min(768, rpmBar / 5000 * 768);
        float gw = (float) Math.min(768, rpmGhost / 5000 * 768);
        // 2200 rpm부터는 오르내림과 상관없이 주황·빨강, 그 아래에서만 오름/내림 색을 쓴다
        int col = toneColor(rt, Gx.FILL);
        // UI 강화: 내려갈 때 막대 색을 따라가는 옅은 꼬리를 막대 뒤에 남긴다
        if (fx && gw >= 8 && gw > bw + 3) g.rect(16 + bw - 1, 12, gw - bw + 1, 22, 4, UiFx.mix(col, Gx.BG, .55));
        if (bw >= 8) {
            g.rect(16, 12, bw, 22, 4, col);
            if (fx) {
                // 막대 끝의 밝은 띠: 막대 색을 밝힌 색. 오르내리는 동안 굵어지고, 높은 회전수에서는 숨쉬듯 오르내린다
                float cap = 3 + (rpmTrend != UiFx.FLAT ? 5 * (float) rpmRate : 0)
                    + (rpmHeat > 0 ? 4 * (float) (UiFx.pulse(now) * rpmHeat) : 0);
                cap = Math.min(cap, bw);
                g.rect(16 + bw - cap, 12, cap, 22, 2, UiFx.mix(col, 0xffffffff, .45));
            }
        }
        if (Double.isNaN(rpm) && core.noEngineSignal()) g.text(NO_ENGINE, 400, 28, 16, Gx.DIM, false, Gx.CENTER, 740);
        else if (Double.isNaN(rpm) && core.obd.status().contains("엿듣는 중")) g.text("OBD 엿듣는 중 · RPM은 TCM 2201A0 응답을 기다리는 중", 400, 28, 16, Gx.DIM, false, Gx.CENTER, 740);
        for (int i = 0; i < 5; i++) g.text("" + i, 16 + i * 153.6f, 54, 16, Gx.DIM, false, i == 0 ? Gx.LEFT : Gx.CENTER, 99);
        g.text("×1000  5", 784, 54, 16, Gx.DIM, false, Gx.RIGHT, 120);

        lab("기어", 16, 116, Gx.LEFT);
        g.val(m.gear(), null, 16, 191, 80, 0, Gx.INK, Gx.LEFT, 114);
        float w = g.text("락업", 16, 224, 17, Gx.DIM, false, Gx.LEFT, 60);
        g.val(m.text("lock"), null, 16 + w + 6, 225, 22, 0, Gx.INK, Gx.LEFT, 60);
        g.val(m.text("spd"), null, 243, 193, 120, 0, Gx.INK, Gx.CENTER, 206);
        g.text("km/h", 243, 224, 20, Gx.DIM, false, Gx.CENTER, 99);
        lab("rpm", 468, 110, Gx.RIGHT);
        int rpmInk = toneColor(rt, Gx.INK);
        g.val(Double.isNaN(rpm) ? null : Fmt.comma(Math.round(rpm)), null, 468, 146, 34, 0, rpmInk, Gx.RIGHT, 116);
        lab("순간 소모량", 468, 190, Gx.RIGHT);
        g.val(m.text("flow"), "L/h", 468, 224, 34, 18, Gx.INK, Gx.RIGHT, 116);

        g.rect(478, 70, 306, 192, 6, Gx.PANEL);
        lab("시동 후 연비", 492, 98, Gx.LEFT);
        g.val(m.text("eco"), "km/L", 770, 162, 68, 22, Gx.TRIP, Gx.RIGHT, 278);
        g.rect(492, 184, 278, 1, 0, Gx.LINE);
        lab("총소모량", 492, 211, Gx.LEFT);
        g.val(m.text("used"), "L", 492, 243, 26, 16, Gx.TRIP, Gx.LEFT, 84);
        lab("주행거리", 684, 211, Gx.RIGHT);
        g.val(m.text("dist"), "km", 684, 243, 26, 16, Gx.TRIP, Gx.RIGHT, 104);
        lab("주행시간", 770, 211, Gx.RIGHT);
        g.val(m.text("time"), null, 770, 243, 26, 0, Gx.TRIP, Gx.RIGHT, 80);

        boolean dte = Double.isNaN(m.shown("left")) && !Double.isNaN(m.shown("dte"));
        tile(16, 272, 184.5f, 88, dte ? "주행 가능" : "남은 연료", dte ? "dte" : "left", 42, 70);
        if (m.parked()) {
            if (spot(16, 272, 184.5f, 88, "fuel")) g.frame(17, 273, 182.5f, 86, 5, Gx.INK);
            g.frame(16, 272, 184.5f, 88, 6, Gx.EDGE);
        }
        // 디젤 냉각수 정상 범위 85~95°C: UI 강화일 때만 벗어난 값을 색과 테두리로 강조한다
        int coolInk = ink("cool"), coolEdge = 0;
        double cool = m.shown("cool");
        if (fx && !Double.isNaN(cool)) {
            int cs = UiFx.coolLevel(cool);
            if (cs == UiFx.COOL_COLD) { coolInk = Gx.VAC; coolEdge = Gx.VAC; }
            else if (cs == UiFx.COOL_WARM) { coolInk = Gx.WARN; coolEdge = Gx.WARN; }
            else if (cs == UiFx.COOL_HOT) { coolInk = Gx.ACCENT; coolEdge = Gx.ACCENT; }
        }
        tile(210.5f, 272, 184.5f, 88, "냉각수", "cool", 42, 70, coolInk);
        if (coolEdge != 0) g.frame(210.5f, 272, 184.5f, 88, 6, coolEdge);
        tile(405, 272, 184.5f, 88, "미션오일", "atf", 42, 70);
        tile(599.5f, 272, 184.5f, 88, vacuum() ? "부스트 (음압)" : "부스트", "boost", 42, 70);
    }

    private boolean vacuum() {
        double b = m.shown("boost");
        return !Double.isNaN(b) && Math.round(b * 100) <= -5;
    }

    // ---- F1 게이지 테마 / 시계 테마 (Veloster N 개요·퍼포먼스 화면 참고)

    private static final int F1_BG = 0xff050607, F1_PANEL = 0xff111417, F1_EDGE = 0xff2c3237, F1_INK = 0xfff2f0ec,
        F1_DIM = 0xff959b9f, F1_RED = 0xffff3b30, F1_AMBER = 0xffffd21f, F1_CYAN = 0xff5bc8f5, F1_GREEN = 0xff8fe3b4,
        F1_TRACK = 0xff1b2024,
        /** 2번 페이지 토크 선(보라) — 연비 증강 초록·하락 빨강과 겹치지 않는 중립 채널색. */
        F1_TORQUE = 0xffb6a4ff,
        /** 2번 페이지 연비 하락 보조색(DPF 재생, 부드러운 빨강). WOT는 F1_RED. */
        F1_DROP_SOFT = 0xffe06a60;
    /** 엔진 부하 fill: 반투명 흰색(알파 0x55). */
    private static final int F1_LOAD_FILL = 0x55f4f2ee;
    /** 다이노 부하 밴드 색: L1 파랑 · L2 초록 · L3 주황 · L4 빨강. */
    private static final int F1_DYNO_L1 = 0xff4da3ff, F1_DYNO_L2 = 0xff53d769, F1_DYNO_L3 = 0xffff9f0a, F1_DYNO_L4 = 0xffff453a;

    /** 그래프 눈금(max) 갱신 주기: 눈금이 바뀐 뒤 1분 유지하고, 줄어들 때는 역순으로 한 단계씩 내린다. */
    static final long F1_MAX_HOLD_MS = 60000;

    static final class F1Scale {
        final int base, step, top;
        int max, shown;
        long hold;

        F1Scale(int base, int step, int top) {
            this.base = base;
            this.step = step;
            this.top = top;
            this.max = base;
            this.shown = base;
        }

        /**
         * 정수 눈금 max(규칙).
         * - 값이 max를 넘으면 값이 들어가는 가장 작은 눈금(step 단위, top까지)으로 올리고 1분 유지한다.
         * - 1분이 지나면 지금 값이 들어가는 눈금(need)까지 한 단계 내리고, 다시 1분 뒤 또 한 단계 내린다(역순).
         *   예: 5000 → (1분) 4800 → (1분) 4600 → … → 3000.
         */
        int update(double v, long now) {
            if (!Double.isNaN(v) && v > max) {
                int n = base;
                while (n < v && n < top) n += step;
                if (n > top) n = top;
                if (n > max) {
                    max = n;
                    hold = now + F1_MAX_HOLD_MS;
                }
                return max;
            }
            if (max > base && now >= hold) {
                int need = base;
                if (!Double.isNaN(v) && v > base) {
                    while (need < v && need < top) need += step;
                    if (need > top) need = top;
                }
                if (max - step >= need) {
                    max -= step;
                    hold = now + F1_MAX_HOLD_MS;
                }
            }
            return max;
        }

        /** 화면에 그리는 눈금: max로 부드럽게 따라간다(뚝 끊기지 않게). */
        float shown(double v, long now, long dt) {
            int m = update(v, now);
            float a = dt <= 0 ? 1f : (float) (1 - Math.exp(-dt / 500.0));
            if (Math.abs(m - shown) <= 1) shown = m;
            else shown += (m - shown) * a;
            return shown;
        }

        void reset() { max = base; shown = base; hold = 0; }
    }

    /** RPM 3000부터 200 단위, SPEED 100부터 20 단위, BOOST 0.5 bar부터 0.1 단위(0.1 bar = 1), 차압 60 hPa부터 20 단위. */
    private final F1Scale f1Rpm = new F1Scale(3000, 200, 5000);
    private final F1Scale f1Spd = new F1Scale(100, 20, 200);
    private final F1Scale f1Boost = new F1Scale(5, 1, 20);
    private final F1Scale f1Dp = new F1Scale(60, 20, 300);
    private long f1ScaleAt;
    /** 부스트 그래프: 0.5초마다 한 점, 최근 30초. 차압·배터리·공기량 그래프: 0.5초마다 한 점, 최근 60초. */
    private final float[] f1BoostHist = new float[60], f1DpHist = new float[120];
    private final float[] f1BvHist = new float[120], f1BaHist = new float[120], f1MafHist = new float[120];
    private int f1BoostHead, f1BoostN, f1DpHead, f1DpN, f1BatHead, f1BatN, f1MafHead, f1MafN;
    private long f1BoostAt, f1DpAt, f1BatAt, f1MafAt;

    private void f1BoostSample(double b, long now) {
        if (f1BoostAt == 0) f1BoostAt = now - 500;
        if (now - f1BoostAt < 500) return;
        f1BoostAt = now;
        f1BoostHist[f1BoostHead] = Double.isNaN(b) ? Float.NaN : (float) b;
        f1BoostHead = (f1BoostHead + 1) % f1BoostHist.length;
        if (f1BoostN < f1BoostHist.length) f1BoostN++;
    }

    private void f1DpSample(double v, long now) {
        if (f1DpAt == 0) f1DpAt = now - 500;
        if (now - f1DpAt < 500) return;
        f1DpAt = now;
        f1DpHist[f1DpHead] = Double.isNaN(v) ? Float.NaN : (float) v;
        f1DpHead = (f1DpHead + 1) % f1DpHist.length;
        if (f1DpN < f1DpHist.length) f1DpN++;
    }

    private void f1MafSample(double v, long now) {
        if (f1MafAt == 0) f1MafAt = now - 500;
        if (now - f1MafAt < 500) return;
        f1MafAt = now;
        f1MafHist[f1MafHead] = Double.isNaN(v) ? Float.NaN : (float) v;
        f1MafHead = (f1MafHead + 1) % f1MafHist.length;
        if (f1MafN < f1MafHist.length) f1MafN++;
    }

    /** 배터리 전압·전류를 같은 시각에 한 점씩 쌓는다. */
    private void f1BatSample(double v, double a, long now) {
        if (f1BatAt == 0) f1BatAt = now - 500;
        if (now - f1BatAt < 500) return;
        f1BatAt = now;
        f1BvHist[f1BatHead] = Double.isNaN(v) ? Float.NaN : (float) v;
        f1BaHist[f1BatHead] = Double.isNaN(a) ? Float.NaN : (float) a;
        f1BatHead = (f1BatHead + 1) % f1BvHist.length;
        if (f1BatN < f1BvHist.length) f1BatN++;
    }

    // ---- F1 2번 페이지(추이): 0.5초마다 한 점, 3분 = 360점. 시간은 오른쪽(지금)에서 왼쪽(3분 전)으로 흐른다.
    static final int F1_TR_N = 360;
    private final float[] f1TrSpd = new float[F1_TR_N], f1TrRpm = new float[F1_TR_N], f1TrLoad = new float[F1_TR_N], f1TrTq = new float[F1_TR_N];
    /** 2번 페이지 이벤트·코칭용: 부스트(bar), 순간 소모량(L/h), 재생 여부(1/0, 없으면 NaN). */
    private final float[] f1TrBoost = new float[F1_TR_N], f1TrFlow = new float[F1_TR_N], f1TrRegen = new float[F1_TR_N];
    private int f1TrHead, f1TrN;
    private long f1TrAt;

    private void f1TraceSample(long now) {
        if (f1TrAt == 0) f1TrAt = now - 500;
        if (now - f1TrAt < 500) return;
        f1TrAt = now;
        double sp = m.shown("spd"), rp = m.shown("rpm"), ld = m.shown("load"), tq = m.shown("ctq");
        double bo = m.shown("boost"), fl = m.shown("flow"), rg = m.shown("regen");
        f1TrSpd[f1TrHead] = Double.isNaN(sp) ? Float.NaN : (float) sp;
        f1TrRpm[f1TrHead] = Double.isNaN(rp) ? Float.NaN : (float) rp;
        f1TrLoad[f1TrHead] = Double.isNaN(ld) ? Float.NaN : (float) ld;
        f1TrTq[f1TrHead] = Double.isNaN(tq) ? Float.NaN : (float) tq;
        f1TrBoost[f1TrHead] = Double.isNaN(bo) ? Float.NaN : (float) bo;
        f1TrFlow[f1TrHead] = Double.isNaN(fl) ? Float.NaN : (float) fl;
        f1TrRegen[f1TrHead] = Double.isNaN(rg) ? Float.NaN : (float) (rg > .5 ? 1 : 0);
        f1TrHead = (f1TrHead + 1) % F1_TR_N;
        if (f1TrN < F1_TR_N) f1TrN++;
    }

    /** 마력(PS) = 토크(Nm) × 회전수 ÷ 7023 (1 PS = 75 kgf·m/s = 735.5 W). */
    static float f1Hp(double tq, double rpm) { return (float) (tq * rpm / 7023.0); }

    /**
     * F1 테마 한 화면(Veloster N 05-performance 참고): RPM·SPEED 원형 게이지, 가운데 GEAR·락업·분사량(cc/분),
     * 아래 스탯 타일(미션오일·냉각수·공기량·엔진 부하), 맨 아래 DPF 정보(잔량·재생·온도·차압·흡기·재생 후 주행)와 부스트 그래프.
     * 하단 탭바 없이 화면 전체를 쓰고, 오른쪽 위 설정 단추로 신호 확인 화면을 연다.
     * RPM 눈금은 평소 3000(넘으면 1분간 4000, 4000을 넘으면 1분간 5000), SPEED는 평소 120(넘으면 1분간 140 … 200)이다.
     */
    /** F1 그래프 표본·눈금 갱신. 1번(게이지·그래프)과 2번(추이) 페이지가 같이 쓴다. */
    private void f1Samples(long now) {
        double bv = m.shown("boost"), dpv = m.shown("dp");
        f1BoostSample(bv, now);
        f1Boost.update(Double.isNaN(bv) ? Double.NaN : bv * 10.0, now);
        f1DpSample(dpv, now);
        f1Dp.update(Double.isNaN(dpv) ? Double.NaN : dpv, now);
        f1BatSample(m.shown("bv"), m.shown("ba"), now);
        f1MafSample(m.shown("maf"), now);
        f1TraceSample(now);
    }

    /**
     * F1 1번 페이지: RPM·SPEED 원형 게이지 + GEAR·부스트·공기량·차압·배터리 + 주행·타이어·DPF.
     * - 왼쪽 위: RPM 원형 게이지(가변 눈금), 오른쪽 위: SPEED 원형 게이지(가변 눈금).
     * - 가운데: GEAR 박스(높이 90) 아래로 BOOST → 공기량 → 차압 → 배터리 그래프 4개를 같은 높이(62)로 쌓는다.
     * - 왼쪽 아래: 미션오일 · 냉각수 · 흡기/외기 · 연료온도 작은 타일 4개 + DPF 잔량/온도/재생 후 주행/DPF 황.
     * - 오른쪽 아래: 주행거리/평균연비/주행시간/소모연료량 + 타이어 공기압·온도 2×2.
     */
    private void f1Drive() {
        f1Top("F1", f1ClockText());
        long now = SystemClock.elapsedRealtime();
        double rv = m.shown("rpm"), sv = m.shown("spd"), bv = m.shown("boost");
        long sdt = f1ScaleAt <= 0 ? 250 : Math.max(30, Math.min(1000, now - f1ScaleAt));
        f1ScaleAt = now;
        float rpmMaxF = f1Rpm.shown(rv, now, sdt);
        float spdMaxF = f1Spd.shown(sv, now, sdt);
        float rpm = Double.isNaN(rv) ? 0 : (float) rv, spd = Double.isNaN(sv) ? 0 : (float) sv;
        f1Samples(now);
        // 왼쪽 타코미터
        g.rect(16, 54, 252, 192, 12, F1_PANEL);
        g.frame(16, 54, 252, 192, 12, F1_EDGE);
        f1Gauge(142, "RPM", m.text("rpm"), "×1000", "0", Fmt.num(f1Rpm.max / 1000.0), rpm / rpmMaxF);
        // 가운데 위: GEAR 박스(높이 90) + 아래로 그래프 4개
        f1GearBox();
        float gx = 276, gw = 248, gh = 62f;
        f1BoostGraph(gx, 150, gw, gh, bv, false);
        f1MafGraph(gx, 219, gw, gh, false);
        f1DpGraphBox(gx, 288, gw, gh, false);
        f1BatGraphBox(gx, 357, gw, gh, false);
        // 오른쪽 속도 게이지
        g.rect(532, 54, 252, 192, 12, F1_PANEL);
        g.frame(532, 54, 252, 192, 12, F1_EDGE);
        f1Gauge(658, "SPEED", m.text("spd"), "km/h", "0", "" + f1Spd.max, spd / spdMaxF);
        // 왼쪽 아래: 작은 타일 4개(미션오일 54·냉각수 50·흡기/외기 76·연료온도 54, 간격 6) + DPF 2×3
        f1SmallTile(16, 252, 54, 64, "미션오일", m.text("atf"), "°C", F1_CYAN);
        f1SmallTile(76, 252, 50, 64, "냉각수", m.text("cool"), "°C", coolCol());
        f1SmallTile(132, 252, 76, 64, "흡기/외기", f1IoText(), "°C", F1_CYAN);
        f1SmallTile(214, 252, 54, 64, "연료온도", m.text("fuel"), "°C", F1_CYAN);
        // DPF 2행 3열: 칸마다 라벨 한 줄 위 / 값·단위 아래(22px·11px, 왼쪽 정렬). 열 폭 72·88·64로 값을 안 줄인다.
        g.rect(16, 322, 252, 97, 12, F1_PANEL);
        g.frame(16, 322, 252, 97, 12, F1_EDGE);
        f1KvStack(24, 72, 338, 364, "DPF 잔량", m.text("soot"), "g", sootCol());
        f1KvStack(102, 88, 338, 364, "촉매 온도", m.text("dt"), "°C", F1_INK);
        f1KvStack(196, 64, 338, 364, "DPF 전단", f1DpfFront(), "°C", F1_AMBER);
        f1KvStack(24, 72, 383, 409, "재생 후 주행거리", m.text("km"), "km", F1_GREEN);
        f1KvStack(102, 88, 383, 409, "DPF 황", m.text("sulfur"), "mg", F1_DIM);
        f1KvStack(196, 64, 383, 409, "차압", m.text("dp"), "hPa", f1DpCol());
        // 오른쪽 아래: 주행정보 2행 3열 — DPF 카드와 같은 라벨 한 줄 위 / 값 22px 아래, 왼쪽 정렬(열 폭 72·86·70)
        // 카드 높이 64→74: 두 줄 라벨·값을 22px로 통일해도 여백이 남게 타이어 카드(97→87)와 경계를 조정
        g.rect(532, 252, 252, 74, 10, F1_PANEL);
        g.frame(532, 252, 252, 74, 10, F1_EDGE);
        f1KvStack(540, 72, 266, 286, "주행거리", f1DistNum(), "km", F1_GREEN);
        f1KvStack(616, 86, 266, 286, "평균 연비", m.text("eco"), "km/L", F1_GREEN);
        f1KvStack(706, 70, 266, 286, "남은 연료", m.text("left"), "L", F1_GREEN);
        f1KvStack(540, 72, 299, 319, "주행 시간", m.text("time"), null, F1_GREEN);
        f1KvStack(616, 86, 299, 319, "소모 연료량", m.text("used"), "L", F1_GREEN);
        f1KvStack(706, 70, 299, 319, "주행 가능거리", m.text("dte"), "km", F1_GREEN);
        g.rect(532, 332, 252, 87, 12, F1_PANEL);
        g.frame(532, 332, 252, 87, 12, F1_EDGE);
        g.text("타이어", 544, 351, 12, F1_DIM, true, Gx.LEFT, 50);
        g.text("psi / °C", 586, 351, 9, F1_DIM, false, Gx.LEFT, 40);
        g.text(f1TireSummary(), 770, 351, 10, F1_DIM, false, Gx.RIGHT, 180);
        f1TireCell(595, 382, 0);
        f1TireCell(721, 382, 1);
        f1TireCell(595, 411, 2);
        f1TireCell(721, 411, 3);
    }

    /** 흡기/외기 값: "31 / 22" (없으면 "—"). */
    private String f1IoText() {
        String a = m.text("iat"), b = m.text("out");
        return (a == null ? Gx.NONE : a) + " / " + (b == null ? Gx.NONE : b);
    }

    /** 작은 타일: 라벨 위, 값·단위 아래 — 둘 다 가운데 정렬. */
    private void f1SmallTile(float x, float y, float w, float h, String label, String v, String unit, int col) {
        g.rect(x, y, w, h, 10, F1_PANEL);
        g.frame(x, y, w, h, 10, F1_EDGE);
        g.text(label, x + w / 2, y + 24, 11, F1_DIM, false, Gx.CENTER, w - 12);
        g.val(v, unit, x + w / 2, y + 53, 22, 12, col, Gx.CENTER, w - 12);
    }

    /**
     * GEAR 박스(276,54,248×90): 왼쪽은 `락업 ON` 위에 기어 값 크게, 오른쪽은 2×2 네 칸(라벨 위·값 아래 2단) —
     * 윗줄 `부하량`·`마력`, 아랫줄 `순간분사량`(100 cc/m)·`순간 토크`(ctq Nm).
     * 마력은 순간 토크(ctq Nm) × rpm ÷ 7023(PS), 다이노 마력 단위를 HP로 바꿨으면 HP로 표시한다.
     */
    private void f1GearBox() {
        g.rect(276, 54, 248, 90, 12, F1_PANEL);
        g.frame(276, 54, 248, 90, 12, F1_EDGE);
        boolean lockOn = m.shown("lock") > .5;
        f1GearTogglePair(340, 69, lockOn, f1FuelCut());
        boolean hasGear = m.gear() != null;
        g.text(hasGear ? m.gear() : Gx.NONE, 338, 141, hasGear ? 86 : 40, hasGear ? F1_RED : F1_DIM, true, Gx.CENTER, 126);
        // 오른쪽 2×2: 윗줄 = 부하량·마력, 아랫줄 = 순간분사량·순간 토크 (각 칸 라벨 위 / 값 아래, 빈칸 최소)
        g.text("부하량", 425, 66, 11, F1_DIM, false, Gx.CENTER, 58);
        g.val(m.text("load"), "%", 425, 93, 22, 11, F1_CYAN, Gx.CENTER, 58);
        g.text("마력", 487, 66, 11, F1_DIM, false, Gx.CENTER, 58);
        g.val(f1HpNum(), f1DynoHp ? "HP" : "PS", 487, 93, 22, 11, F1_CYAN, Gx.CENTER, 58);
        g.text("순간분사량", 425, 113, 11, F1_DIM, false, Gx.CENTER, 58);
        g.val(f1CcNum(), "cc/m", 425, 140, 22, 11, F1_INK, Gx.CENTER, 58);
        g.text("순간 토크", 487, 113, 11, F1_DIM, false, Gx.CENTER, 58);
        g.val(m.text("ctq"), "Nm", 487, 140, 22, 11, F1_AMBER, Gx.CENTER, 58);
    }

    /** 순간 마력 숫자: ctq(Nm) × rpm ÷ 7023 = PS, 다이노 단위가 HP면 ×0.9863201. 값이 없으면 null. */
    private String f1HpNum() {
        double tq = m.shown("ctq"), rv = m.shown("rpm");
        if (Double.isNaN(tq) || Double.isNaN(rv)) return null;
        return Fmt.dec(f1Hp(tq, rv) * (f1DynoHp ? 0.9863201 : 1.0), 0);
    }

    /** 22ED03 d[38] DPF 전단 배기온(°C = raw×4.7098+99). 최근 135초 안 응답만(요청 주기 120초). */
    private String f1DpfFront() {
        Model.Frame f = m.frame(Obd.SINCE);
        if (f == null || f.d == null || f.d.length <= 38) return null;
        if (m.now - f.t > 135000) return null;
        return Fmt.dec((f.d[38] & 255) * 4.7098 + 99, 0);
    }

    /** DPF 차압 색: 50 이상 빨강, 25 이상 노랑, 그 밖 시안(없으면 회색). */
    private int f1DpCol() {
        double v = m.shown("dp");
        return Double.isNaN(v) ? F1_DIM : v >= 50 ? F1_RED : v >= 25 ? F1_AMBER : F1_CYAN;
    }

    /**
     * GEAR 박스 왼쪽 위 한 줄: `락업 ON/OFF` 옆에 `퓨얼컷 ON/OFF` (라벨 10px, ON/OFF 15px 굵게).
     * 락업 ON·퓨얼컷 ON 모두 초록(연비에 좋은 상태), OFF는 회색. 묶음 전체를 cx 가운데로 맞춘다.
     */
    private void f1GearTogglePair(float cx, float y, boolean lockOn, boolean fuelCut) {
        float ls = 10f, vs = 15f, gap = 3f, pairGap = 6f;
        String lv = lockOn ? "ON" : "OFF", fv = fuelCut ? "ON" : "OFF";
        float lw = g.width("락업", ls, false), lvw = g.width(lv, vs, true);
        float fw = g.width("퓨얼컷", ls, false), fvw = g.width(fv, vs, true);
        float total = lw + gap + lvw + pairGap + fw + gap + fvw;
        float x = cx - total / 2f;
        g.text("락업", x, y, ls, F1_DIM, false, Gx.LEFT, 999);
        g.text(lv, x + lw + gap, y, vs, lockOn ? F1_GREEN : F1_DIM, true, Gx.LEFT, 999);
        float x2 = x + lw + gap + lvw + pairGap;
        g.text("퓨얼컷", x2, y, ls, F1_DIM, false, Gx.LEFT, 999);
        g.text(fv, x2 + fw + gap, y, vs, fuelCut ? F1_GREEN : F1_DIM, true, Gx.LEFT, 999);
    }

    /** 퓨얼컷(오버런 연료 차단): 주행 중(속도 ≥0.5) 순간 소모량이 0.05 L/h 미만. 분석>에코 '연료 차단'과 같은 조건. */
    static boolean fuelCut(double flow, double spd) {
        return !Double.isNaN(flow) && !Double.isNaN(spd) && spd >= .5 && flow < .05;
    }

    private boolean f1FuelCut() {
        return fuelCut(m.shown("flow"), m.shown("spd"));
    }

    /**
     * GEAR 박스 오른쪽 한 줄: 라벨(작게, 회색) 오른쪽에 값(굵게, 색) + 단위(작게, 회색)를 붙여 한 줄로 그린다.
     * 줄 전체를 cx 가운데로 맞추고, maxW 보다 넓으면 글자 크기를 함께 줄여 넘치지 않게 한다.
     */
    private void f1GearLine(float cx, float y, String label, float ls, String val, float vs, String unit, float us, int valCol, float maxW) {
        String v = val == null ? Gx.NONE : val;
        float gap = 5, ugap = 4;
        float lw = g.width(label, ls, false);
        float vw = g.width(v, vs, true);
        float uw = unit != null && unit.length() > 0 ? ugap + g.width(unit, us, false) : 0;
        float total = lw + gap + vw + uw;
        float k = total > maxW ? maxW / total : 1f;
        float x = cx - total * k / 2;
        g.text(label, x, y, ls * k, F1_DIM, false, Gx.LEFT, 999);
        g.text(v, x + (lw + gap) * k, y, vs * k, valCol, true, Gx.LEFT, 999);
        if (uw > 0) g.text(unit, x + (lw + gap + vw + ugap) * k, y, us * k, F1_DIM, false, Gx.LEFT, 999);
    }

    /**
     * 맨 아래 4블록: ① DPF 잔량/온도 + 재생 후 주행/황(2×2) ② DPF 차압 그래프
     * ③ 타이어 공기압·온도(타이어 배치 2×2, 위치 라벨 없이) ④ 배터리(전압·전류 한 그래프에 두 색).
     */
    private void f1Bottom() {
        // ① DPF: 잔량 / 온도, 재생 후 주행 / 황
        g.rect(16, 322, 232, 97, 12, F1_PANEL);
        g.frame(16, 322, 232, 97, 12, F1_EDGE);
        // 2×2 칸마다 가운데 정렬: 왼쪽 칸 중심 74, 오른쪽 칸 중심 190
        g.text("DPF 잔량", 74, 338, 11, F1_DIM, false, Gx.CENTER, 104);
        g.val(m.text("soot"), "g", 74, 360, 18, 11, sootCol(), Gx.CENTER, 104);
        g.text("온도", 190, 338, 11, F1_DIM, false, Gx.CENTER, 104);
        g.val(m.text("dt"), "°C", 190, 360, 18, 11, F1_INK, Gx.CENTER, 104);
        g.text("재생 후 주행", 74, 384, 11, F1_DIM, false, Gx.CENTER, 104);
        g.val(m.text("km"), "km", 74, 406, 18, 11, F1_GREEN, Gx.CENTER, 104);
        g.text("DPF 황", 190, 384, 11, F1_DIM, false, Gx.CENTER, 104);
        g.val(m.text("sulfur"), "mg", 190, 406, 18, 11, F1_DIM, Gx.CENTER, 104);
        // ② DPF 차압 그래프
        f1DpGraphBox(256, 322, 176, 97);
        // ③ 타이어 공기압·온도 (타이어 배치 2×2: 앞줄 왼/오른, 뒷줄 왼/오른)
        g.rect(440, 322, 128, 97, 12, F1_PANEL);
        g.frame(440, 322, 128, 97, 12, F1_EDGE);
        g.text("타이어", 452, 340, 12, F1_DIM, true, Gx.LEFT, 50);
        g.text("psi / °C", 556, 340, 10, F1_DIM, false, Gx.RIGHT, 48);
        // 2×2 칸 가운데 정렬(열 중심 472·536, 줄 371·403)
        f1TireCell(472, 371, 0);
        f1TireCell(536, 371, 1);
        f1TireCell(472, 403, 2);
        f1TireCell(536, 403, 3);
        // ④ 배터리: 전압(10~15 V 고정) + 전류(실측 민맥스) 한 그래프, 색으로 구분
        f1BatGraphBox(576, 322, 208, 97);
    }

    /**
     * F1 2번 페이지: 최근 3분 추이. 세로 3단 — 위=속도(시안 막대)+1분 구간 평균연비(초록 선),
     * 가운데=이벤트 정보 띠(연비 증강 연료차단=초록 ↔ 연비 하락 WOT=빨강·DPF 재생=부드러운 빨강),
     * 아래=RPM(노랑/빨강 막대)+토크(보라 선)+부스트(흰 선).
     * 오른쪽 끝이 지금, 왼쪽이 3분 전 — 새 표본이 들어오면 왼쪽으로 흐른다. 0.5초마다 한 점(360점=3분).
     */
    private void f1Trace() {
        f1Top("F1", f1ClockText());
        long now = SystemClock.elapsedRealtime();
        f1Samples(now);
        float x = 16, y = 54, w = 768, h = 362;
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        int n = f1TrN;
        float mxS = Float.NaN, mxR = Float.NaN, mxT = Float.NaN, mxB = Float.NaN;
        float sumS = 0, sumR = 0, sumT = 0, sumSp = 0, sumFl = 0;
        int cntS = 0, cntR = 0, cntT = 0, cntCut = 0, cntWot = 0, cntMove = 0, cntSteady = 0;
        // 오래된 표본부터(왼쪽→오른쪽) 훑어 최대·평균·연료차단·WOT·정속·3분 연비를 계산
        float prevSp = Float.NaN;
        for (int k = n - 1; k >= 0; k--) {
            int idx = (f1TrHead - 1 - k + F1_TR_N * 2) % F1_TR_N;
            float sv = f1TrSpd[idx], rv = f1TrRpm[idx], tv = f1TrTq[idx], lv = f1TrLoad[idx], bv = f1TrBoost[idx], fv = f1TrFlow[idx];
            if (!Float.isNaN(sv)) { if (Float.isNaN(mxS) || sv > mxS) mxS = sv; sumS += sv; cntS++; }
            if (!Float.isNaN(rv)) { if (Float.isNaN(mxR) || rv > mxR) mxR = rv; sumR += rv; cntR++; }
            if (!Float.isNaN(tv)) { if (Float.isNaN(mxT) || tv > mxT) mxT = tv; sumT += tv; cntT++; }
            if (!Float.isNaN(bv) && (Float.isNaN(mxB) || bv > mxB)) mxB = bv;
            if (!Float.isNaN(fv) && !Float.isNaN(sv)) { sumSp += sv; sumFl += Math.max(0f, fv); }
            if (fuelCut(fv, sv)) cntCut++;
            if (!Float.isNaN(lv) && lv >= 80f) cntWot++;
            if (!Float.isNaN(sv) && sv >= 10f) {
                cntMove++;
                if (!Float.isNaN(prevSp) && Math.abs(sv - prevSp) <= 1f) cntSteady++;
            }
            if (!Float.isNaN(sv)) prevSp = sv;
        }
        // 오른쪽 끝(가장 새 표본) = 지금 값
        float curS = Float.NaN, curR = Float.NaN, curL = Float.NaN, curT = Float.NaN, curB = Float.NaN, curF = Float.NaN, curG = Float.NaN, prevS = Float.NaN;
        if (n > 0) {
            int ci = (f1TrHead - 1 + F1_TR_N) % F1_TR_N;
            curS = f1TrSpd[ci]; curR = f1TrRpm[ci]; curL = f1TrLoad[ci]; curT = f1TrTq[ci]; curB = f1TrBoost[ci]; curF = f1TrFlow[ci]; curG = f1TrRegen[ci];
            if (n > 1) prevS = f1TrSpd[(f1TrHead - 2 + F1_TR_N) % F1_TR_N];
        }
        // 아래 레인 라인: 1분(120표본) 이동 구간 평균연비(km/L = Σ속도/Σ유량). 연료량이 너무 적은 구간은 값 없음.
        float[] eco = new float[n];
        double wS = 0, wF = 0;
        float mxE = Float.NaN;
        for (int i = 0; i < n; i++) {
            int ei = (f1TrHead - n + i + F1_TR_N * 2) % F1_TR_N;
            float sv = f1TrSpd[ei], fv = f1TrFlow[ei];
            if (!Float.isNaN(sv) && !Float.isNaN(fv)) { wS += sv; wF += Math.max(0f, fv); }
            if (i >= 120) {
                int oi = (f1TrHead - n + i - 120 + F1_TR_N * 2) % F1_TR_N;
                float os = f1TrSpd[oi], of = f1TrFlow[oi];
                if (!Float.isNaN(os) && !Float.isNaN(of)) { wS -= os; wF -= Math.max(0f, of); }
            }
            if (wF > 0 && wS > 0 && wF * (0.5 / 3600.0) > 0.005) {
                eco[i] = (float) (wS / wF);
                if (Float.isNaN(mxE) || eco[i] > mxE) mxE = eco[i];
            } else eco[i] = Float.NaN;
        }
        float by1 = y + 24, by2 = y + 42, by3 = y + 60;
        // 1행: 지금 값 네 개(속도 시안 / 토크 초록 / 부스트 흰색 / RPM 노랑)
        float lx = x + 16;
        float tw = g.text("속도", lx, by1, 15, F1_CYAN, true, Gx.LEFT, 40);
        g.val(Float.isNaN(curS) ? null : Fmt.dec(curS, 0), "km/h", lx + tw + 8, by1 + 1, 22, 11, F1_CYAN, Gx.LEFT, 120);
        g.text(cntS > 0 ? "최대 " + Fmt.dec(mxS, 0) + " · 평균 " + Fmt.dec(sumS / cntS, 0) : "", lx, by2, 11, F1_DIM, false, Gx.LEFT, 200);
        float tx = x + 230;
        tw = g.text("토크", tx, by1, 15, F1_TORQUE, true, Gx.LEFT, 40);
        g.val(Float.isNaN(curT) ? null : Fmt.dec(curT, 0), "Nm", tx + tw + 8, by1 + 1, 22, 11, F1_TORQUE, Gx.LEFT, 120);
        g.text(cntT > 0 ? "최대 " + Fmt.dec(mxT, 0) + " · 평균 " + Fmt.dec(sumT / cntT, 0) : "", tx, by2, 11, F1_DIM, false, Gx.LEFT, 200);
        float bx = x + 438;
        tw = g.text("부스트", bx, by1, 15, F1_INK, true, Gx.LEFT, 50);
        g.val(Float.isNaN(curB) ? null : Fmt.signed(curB, 2), "bar", bx + tw + 8, by1 + 1, 22, 11, F1_INK, Gx.LEFT, 130);
        g.text(Float.isNaN(mxB) ? "" : "최대 " + Fmt.signed(mxB, 2) + " bar", bx, by2, 11, F1_DIM, false, Gx.LEFT, 160);
        float rx = x + w - 16;
        float vwR = g.val(Float.isNaN(curR) ? null : Fmt.dec(curR, 0), "rpm", rx, by1 + 1, 22, 11, F1_AMBER, Gx.RIGHT, 120);
        float rw0 = g.width("RPM", 15, true);
        g.text("RPM", rx - vwR - 8, by1, 15, F1_AMBER, true, Gx.RIGHT, 40);
        g.text(cntR > 0 ? "최대 " + Fmt.dec(mxR, 0) + " · 평균 " + Fmt.dec(sumR / cntR, 0) : "", rx, by2, 11, F1_DIM, false, Gx.RIGHT, 200);
        // 3행 왼쪽: 3분 요약(연료차단 초록 · WOT 앰버 · 정속 시안 · 평균연비 흰색)
        String cutTxt = "연료차단 " + f1TrSecs(cntCut * 0.5);
        String wotTxt = "WOT " + f1TrSecs(cntWot * 0.5);
        String steadyTxt = "정속 " + (cntMove > 0 ? Fmt.dec(100.0 * cntSteady / cntMove, 0) : "—") + "%";
        String eco1Txt = "1분 평균연비 " + (n > 0 && !Float.isNaN(eco[n - 1]) ? Fmt.dec(eco[n - 1], 1) + " km/L" : "—");
        String eco3Txt = "3분 평균연비 " + (sumFl > 1e-6 && sumSp > 0 ? Fmt.dec(sumSp / sumFl, 1) + " km/L" : "—");
        float sx = lx;
        float sw = g.text(cutTxt, sx, by3, 11, F1_GREEN, false, Gx.LEFT, 180); sx += sw;
        sw = g.text(" · ", sx, by3, 11, F1_DIM, false, Gx.LEFT, 30); sx += sw;
        sw = g.text(wotTxt, sx, by3, 11, F1_RED, false, Gx.LEFT, 160); sx += sw;
        sw = g.text(" · ", sx, by3, 11, F1_DIM, false, Gx.LEFT, 30); sx += sw;
        sw = g.text(steadyTxt, sx, by3, 11, F1_CYAN, false, Gx.LEFT, 160); sx += sw;
        sw = g.text(" · ", sx, by3, 11, F1_DIM, false, Gx.LEFT, 30); sx += sw;
        sw = g.text(eco1Txt, sx, by3, 11, F1_GREEN, false, Gx.LEFT, 200); sx += sw;
        sw = g.text(" · ", sx, by3, 11, F1_DIM, false, Gx.LEFT, 30); sx += sw;
        g.text(eco3Txt, sx, by3, 11, F1_INK, false, Gx.LEFT, 200);
        // 3행 오른쪽: 지금 상태 한 줄 코칭
        String coach = "—";
        int coachCol = F1_DIM;
        if (n > 0) {
            if (fuelCut(curF, curS)) { coach = "지금 연료 차단 — 연료 0"; coachCol = F1_GREEN; }
            else if (!Float.isNaN(curG) && curG > .5f) { coach = "DPF 재생 중 — 연비 하락"; coachCol = F1_RED; }
            else if (!Float.isNaN(curL) && curL >= 80f) { coach = "WOT — 연비 하락 구간"; coachCol = F1_RED; }
            else if (!Float.isNaN(curS) && curS < .5f) { coach = "정차 중"; coachCol = F1_DIM; }
            else if (!Float.isNaN(curS) && !Float.isNaN(prevS) && curS >= 10f && Math.abs(curS - prevS) <= 1f) { coach = "정속 — 연비 양호"; coachCol = F1_GREEN; }
            else if (!Float.isNaN(curS) && !Float.isNaN(prevS) && curS > prevS + 1f) { coach = "가속 중"; coachCol = F1_AMBER; }
            else if (!Float.isNaN(curS) && !Float.isNaN(prevS) && curS < prevS - 1f) { coach = "감속 중"; coachCol = F1_CYAN; }
            else { coach = "주행 중"; coachCol = F1_DIM; }
        }
        g.text(coach, rx, by3, 12, coachCol, true, Gx.RIGHT, 220);
        // 그래프 영역: 왼쪽 속도·RPM 눈금(50), 오른쪽 부스트·토크 눈금(50), 위 머리줄 74, 아래 시간 라벨 22
        // 세로 3단: 위=속도(+연비 선), 가운데=이벤트 정보 띠(연료차단·WOT·DPF 재생), 아래=RPM(+토크·부스트 선)
        float px0 = x + 50, pw = w - 106, py0 = y + 74, ph = h - 74 - 22, py1 = py0 + ph;
        float cy = py0 + ph / 2f;
        float stripH = 12, stripY = cy - stripH / 2f, stripB = stripY + stripH;
        float topBase = stripY - 1, topLane = topBase - py0, botBase = stripB + 1, botLane = py1 - botBase;
        g.rect(px0, py0, pw, ph, 4, F1_BG);
        for (int i = 1; i < 4; i++) g.rect(px0, Math.round(py0 + ph * i / 4f), pw, 1, 0, F1_TRACK);
        for (int i = 1; i < 6; i++) g.rect(Math.round(px0 + pw * i / 6f), py0, 1, ph, 0, F1_TRACK);
        g.rect(px0, stripY, pw, stripH, 0, F1_TRACK);
        float hiS = f1NiceHi(mxS, 40f, 20f, 240f), hiR = f1NiceHi(mxR, 1500f, 500f, 6000f);
        float hiT = f1NiceHi(mxT, 100f, 100f, 600f), hiB = f1NiceHi(mxB, 1f, 0.5f, 3f);
        float hiEco = f1NiceHi(mxE, 20f, 10f, 50f);
        g.text(Fmt.dec(hiS, 0), px0 - 6, py0 + 10, 10, F1_CYAN, false, Gx.RIGHT, 40);
        g.text("0", px0 - 6, cy + 4, 10, F1_DIM, false, Gx.RIGHT, 40);
        g.text(Fmt.dec(hiR, 0), px0 - 6, py1, 10, F1_AMBER, false, Gx.RIGHT, 40);
        g.text(Fmt.dec(hiEco, 0) + " km/L", px0 + pw + 5, py0 + 10, 10, F1_GREEN, false, Gx.LEFT, 46);
        g.text(Fmt.dec(hiB, 1) + " bar", px0 + pw + 5, py1 - 13, 10, F1_INK, false, Gx.LEFT, 46);
        g.text(Fmt.dec(hiT, 0) + " Nm", px0 + pw + 5, py1, 10, F1_TORQUE, false, Gx.LEFT, 46);
        float dx = pw / (F1_TR_N - 1), px1 = px0 + pw;
        // 막대는 칸 폭 3px(2px 막대 + 1px 간격, 최대 220칸)으로 픽셀에 맞춰 고정한다.
        // 예전 1.5px 막대 + 0.34px 간격은 소수 좌표 안티앨리어싱 때문에 실차에서 두께가 들쭉날쭉하고 가늘어 보였다.
        int bars = n > 0 ? Math.max(1, (int) Math.round(n * 220.0 / F1_TR_N)) : 0;
        float[] bS = new float[bars], bR = new float[bars];
        boolean[] bCut = new boolean[bars], bWot = new boolean[bars], bReg = new boolean[bars];
        for (int b = 0; b < bars; b++) {
            int ks = (int) Math.floor(b * n / (double) bars);
            int ke = Math.max(ks + 1, (int) Math.floor((b + 1) * n / (double) bars));
            double ss = 0, rr = 0;
            int cs = 0, cr = 0;
            for (int k = ks; k < ke && k < n; k++) {
                int idx = (f1TrHead - 1 - k + F1_TR_N * 2) % F1_TR_N;
                float sv = f1TrSpd[idx], rv = f1TrRpm[idx], lv = f1TrLoad[idx];
                if (!Float.isNaN(sv)) { ss += sv; cs++; }
                if (!Float.isNaN(rv)) { rr += rv; cr++; }
                if (fuelCut(f1TrFlow[idx], sv)) bCut[b] = true;
                if (!Float.isNaN(lv) && lv >= 80f) bWot[b] = true;
                if (!Float.isNaN(f1TrRegen[idx]) && f1TrRegen[idx] > .5f) bReg[b] = true;
            }
            bS[b] = cs > 0 ? (float) (ss / cs) : Float.NaN;
            bR[b] = cr > 0 ? (float) (rr / cr) : Float.NaN;
        }
        float bStart = Math.round(px0 + (pw - (bars * 3 - 1)) / 2f);
        for (int b = 0; b < bars; b++) {
            float bxw = bStart + (bars - 1 - b) * 3;
            if (bReg[b]) g.rect(bxw, py0, 2, ph, 0, 0x30e06a60);
            if (!Float.isNaN(bS[b])) {
                float hh = topLane * Math.min(1f, Math.max(0f, bS[b] / hiS));
                if (hh > 0.5f) g.rect(bxw, topBase - hh, 2, hh, 0, F1_CYAN);
            }
            if (!Float.isNaN(bR[b])) {
                float hh = botLane * Math.min(1f, Math.max(0f, bR[b] / hiR));
                if (hh > 0.5f) g.rect(bxw, botBase, 2, hh, 0, bR[b] >= 4200 ? F1_RED : F1_AMBER);
            }
            // 가운데 정보 띠: 연비 증강 연료차단(초록) ↔ 연비 하락 WOT(빨강) > DPF 재생(부드러운 빨강)
            int cellCol = 0;
            if (bCut[b]) cellCol = F1_GREEN;
            else if (bWot[b]) cellCol = F1_RED;
            else if (bReg[b]) cellCol = F1_DROP_SOFT;
            if (cellCol != 0) g.rect(bxw, stripY + 2, 3, stripH - 4, 0, cellCol);
        }
        // 가운데 띠 오른쪽 작은 범례(색 = 띠 색)
        g.text("연료차단", px0 + pw + 5, cy - 1, 10, F1_GREEN, false, Gx.LEFT, 46);
        g.text("WOT", px0 + pw + 5, cy + 10, 10, F1_RED, false, Gx.LEFT, 46);
        g.text("DPF 재생", px0 + pw + 5, cy + 21, 10, F1_DROP_SOFT, false, Gx.LEFT, 46);
        // 위(속도 막대 위): 1분 구간 평균연비(초록 선)를 정보 띠 위로 겹치고, 현재 1분 평균은 가로 기준선으로 보여준다
        float curEco = n > 0 ? eco[n - 1] : Float.NaN;
        if (n > 0) {
            if (!Float.isNaN(curEco)) {
                float c = Math.max(0f, Math.min(hiEco, curEco));
                float hy = Math.round(topBase - 2 - (topLane - 2) * c / hiEco);
                g.rect(px0, hy, pw, 1, 0, 0xcc8fe3b4);
            }
            Path ep = new Path();
            boolean eOn = false, eAny = false;
            for (int k = n - 1; k >= 0; k--) {
                int i = n - 1 - k;
                float ev = eco[i];
                if (Float.isNaN(ev)) { eOn = false; continue; }
                float c = Math.max(0f, Math.min(hiEco, ev));
                float px = px0 + pw - k * dx, py = topBase - 2 - (topLane - 2) * c / hiEco;
                if (eOn) ep.lineTo(px, py); else { ep.moveTo(px, py); eOn = true; }
                eAny = true;
            }
            if (eAny) { g.path(ep, 4.2f, F1_BG); g.path(ep, 2.2f, F1_GREEN); }
        }
        // 아래(RPM 막대 위): 토크(보라 선)와 부스트(흰 선)를 정보 띠 아래로 함께 겹친다
        if (n > 0) {
            Path bp = new Path(), tp = new Path();
            boolean bOn = false, tOn = false, bAny = false, tAny = false;
            for (int k = n - 1; k >= 0; k--) {
                int idx = (f1TrHead - 1 - k + F1_TR_N * 2) % F1_TR_N;
                float px = px0 + pw - k * dx;
                float bv = f1TrBoost[idx];
                if (Float.isNaN(bv)) bOn = false;
                else {
                    float c = Math.max(0f, Math.min(hiB, bv));
                    float py = botBase + 2 + (botLane - 2) * c / hiB;
                    if (bOn) bp.lineTo(px, py); else { bp.moveTo(px, py); bOn = true; }
                    bAny = true;
                }
                float tv = f1TrTq[idx];
                if (Float.isNaN(tv)) tOn = false;
                else {
                    float c = Math.max(0f, Math.min(hiT, tv));
                    float py = botBase + 2 + (botLane - 2) * c / hiT;
                    if (tOn) tp.lineTo(px, py); else { tp.moveTo(px, py); tOn = true; }
                    tAny = true;
                }
            }
            if (bAny) { g.path(bp, 4.2f, F1_BG); g.path(bp, 2.2f, F1_INK); }
            if (tAny) { g.path(tp, 4.2f, F1_BG); g.path(tp, 2.2f, F1_TORQUE); }
        }
        g.text("3분 전", px0, y + h - 8, 10, F1_DIM, false, Gx.LEFT, 60);
        g.text("1:30 전", px0 + pw / 2, y + h - 8, 10, F1_DIM, false, Gx.CENTER, 60);
        g.text("지금", px0 + pw, y + h - 8, 10, F1_DIM, false, Gx.RIGHT, 60);
    }

    /** 이벤트 시간 글자: 10초 이상은 정수 초, 그 아래는 0.5초 단위 소수 1자리. */
    private static String f1TrSecs(double sec) {
        if (sec <= 0) return "0초";
        return sec >= 10 ? Fmt.dec(sec, 0) + "초" : Fmt.dec(sec, 1) + "초";
    }

    /** k번째 표본의 x 자리(k=0 이 가장 새 점, 오른쪽 끝). k가 커질수록 왼쪽(과거)으로 간다. */
    static float f1TraceX(float px0, float pw, int k) {
        return px0 + pw - k * (pw / (F1_TR_N - 1));
    }

    /** 눈금 상한: 보이는 최대값을 step 단위로 올림(min 이상, top 이하). */
    static float f1NiceHi(float mx, float min, float step, float top) {
        if (Float.isNaN(mx) || mx < min) return min;
        float v = (float) Math.ceil(mx / step) * step;
        return Math.min(top, Math.max(min, v));
    }

    /**
     * F1 3번 페이지: 다이노그래프. x = 회전수 1000~5500 rpm(1000~4000은 500, 초과는 250 단위 눈금), 왼쪽 y = 마력(PS/HP), 오른쪽 y = 토크(Nm/kgf·m).
     * 이번 달 누적 버킷(core.dyno, 37 rpm 밴드 × 4 부하 밴드) 중 저·중부하(L1/L2)는 hit>=3, 고부하(L3·L4, 80% 이상)는 hit>=1인 셀만 그린다.
     * 부하 4종 색: L1 파랑 · L2 초록 · L3 주황 · L4 빨강. 마력=실선, 토크=점선.
     * 위쪽 마력·토크 글자를 누르면 각각 PS↔HP, Nm↔kgf·m 로 바뀐다.
     */
    private void f1Dyno() {
        f1Top("F1", f1ClockText());
        long now = SystemClock.elapsedRealtime();
        f1Samples(now);
        Dyno dy = core.dyno;
        boolean hp = f1DynoHp, kgf = f1DynoTorqueKgf;
        float pFactor = hp ? 0.9863201f : 1f;
        float tFactor = kgf ? (1f / 9.80665f) : 1f;
        String pUnit = hp ? "HP" : "PS", tUnit = kgf ? "kgf·m" : "Nm";
        float maxP = Float.NaN, maxT = Float.NaN, rpmP = 0, rpmT = 0;
        int maxPlb = 0, maxTlb = 0;
        for (int ri = 0; ri < Dyno.RPM_BANDS; ri++) {
            int rpm = Dyno.rpmAt(ri);
            for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) {
                if (!dy.visible(ri, lb)) continue;
                double tm = dy.torqueMax(ri, lb) * tFactor, pm = dy.hpMax(ri, lb) * pFactor;
                if (Float.isNaN(maxT) || tm > maxT) { maxT = (float) tm; rpmT = rpm; maxTlb = lb; }
                if (Float.isNaN(maxP) || pm > maxP) { maxP = (float) pm; rpmP = rpm; maxPlb = lb; }
            }
        }
        float hiP = f1NiceHi(maxP, 50f, 50f, 300f);
        float hiT;
        if (kgf) {
            hiT = Float.isNaN(maxT) || maxT < 25f ? 25f : Math.min(150f, (float) Math.ceil(maxT / 25f) * 25f);
        } else {
            hiT = f1NiceHi(maxT, 100f, 100f, 600f);
        }
        float x = 16, y = 54, w = 768, h = 362;
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        // 왼쪽 위: 실선 스와치 + 마력(터치로 PS↔HP), 오른쪽 위: 점선 스와치 + 토크(터치로 Nm↔kgf·m)
        g.rect(x + 16, y + 16, 18, 2.5f, 1, F1_CYAN);
        g.text("마력 (" + pUnit + ")", x + 40, y + 22, 13, F1_CYAN, true, Gx.LEFT, 140);
        spot(x + 12, y + 6, 150, 28, "dyno:hp");
        String month = core.dynoLog.month();
        String tail = (month == null ? "" : month + " ") + "누적";
        String loadTitle = "부하량 :";
        String[] loadNames = {"저", "중", "고", "최고"};
        float tw0 = g.width(loadTitle, 11, false) + 8;
        float[] lws = new float[loadNames.length];
        float items = 0;
        for (int lb = 0; lb < loadNames.length; lb++) {
            lws[lb] = g.width(loadNames[lb], 12, true);
            items += 9 + 4 + lws[lb] + (lb < loadNames.length - 1 ? 9 : 0);
        }
        float tailW = g.width(tail, 12, false);
        float cx0 = x + w / 2 - (tw0 + items + 14 + tailW) / 2;
        float cxp = cx0;
        g.text(loadTitle, cxp, y + 22, 11, F1_DIM, false, Gx.LEFT, 60);
        cxp += tw0;
        for (int lb = 0; lb < loadNames.length && lb < Dyno.LOAD_BANDS; lb++) {
            int col = f1DynoColor(lb);
            g.rect(cxp, y + 13.5f, 9, 9, 2, col);
            g.text(loadNames[lb], cxp + 12, y + 22, 12, col, true, Gx.LEFT, 30);
            cxp += 9 + 4 + lws[lb] + 9;
        }
        g.text(tail, cxp + 5, y + 22, 12, F1_DIM, false, Gx.LEFT, 120);
        String tHead = "토크 (" + tUnit + ")";
        float rw = g.width(tHead, 13, true);
        float rtx = x + w - 16 - rw;
        g.text(tHead, rtx, y + 22, 13, F1_AMBER, true, Gx.LEFT, 140);
        Path dsw = new Path();
        f1DashSegment(dsw, rtx - 26, y + 17.2f, rtx - 8, y + 17.2f, 5f, 3f);
        g.path(dsw, 2.2f, F1_AMBER);
        spot(rtx - 30, y + 6, rw + 34, 28, "dyno:kgf");
        if (Float.isNaN(maxT)) {
            g.text("최대 마력 —", x + 16, y + 52, 15, F1_CYAN, true, Gx.LEFT, 360);
            g.text("최대 토크 —", x + w - 16, y + 52, 15, F1_AMBER, true, Gx.RIGHT, 360);
        } else {
            String sp = "최대 마력 " + Fmt.dec(maxP, 0) + " " + pUnit + " @ " + Fmt.dec(rpmP, 0) + " rpm";
            String st = "최대 토크 " + Fmt.dec(maxT, kgf ? 1 : 0) + " " + tUnit + " @ " + Fmt.dec(rpmT, 0) + " rpm";
            g.text(sp, x + 16, y + 52, 15, F1_CYAN, true, Gx.LEFT, 360);
            g.text(st, x + w - 16, y + 52, 15, F1_AMBER, true, Gx.RIGHT, 360);
        }
        // 그래프 영역: 왼쪽 마력 눈금 52, 오른쪽 토크 눈금 52, 위 최대값 한 줄 62, 아래 x축 28
        int xMax = dynoXMax(dy);
        float px0 = x + 52, pw = w - 104, py0 = y + 62, ph = h - 62 - 28;
        float py1 = py0 + ph, px1 = px0 + pw;
        g.rect(px0, py0, pw, ph, 4, F1_BG);
        for (int i = 1; i < 5; i++) g.rect(px0, py0 + ph * i / 5f, pw, 1, 0, F1_TRACK);
        // x축: 1000~4000은 500 간격, 4000 초과는 250 간격. 데이터가 있는 마지막 고RPM 밴드까지만 그린다.
        for (int v = Dyno.RPM_FIRST; v <= xMax; ) {
            float vx = dynoX(px0, pw, v, xMax);
            if (v > Dyno.RPM_FIRST && v < xMax) g.rect(vx, py0, 1, ph, 0, F1_TRACK);
            g.text(String.valueOf(v), vx, py1 + 15, 10, F1_DIM, false, Gx.CENTER, 44);
            v += v < Dyno.RPM_LAST ? 500 : Dyno.HIGH_STEP;
        }
        for (int i = 0; i <= 5; i++) {
            float yy = py1 - ph * i / 5f;
            g.text(Fmt.dec(hiP * i / 5f, 0), px0 - 6, yy + 4, 10, F1_CYAN, false, Gx.RIGHT, 44);
            g.text(Fmt.dec(hiT * i / 5f, 0), px1 + 6, yy + 4, 10, F1_AMBER, false, Gx.LEFT, 44);
        }
        // 부하 밴드별 선: 마력=실선, 토크=점선. 점은 그 밴드 색(파랑/초록/주황/빨강).
        Path[] solid = new Path[Dyno.LOAD_BANDS], dashed = new Path[Dyno.LOAD_BANDS];
        boolean[] hasSolid = new boolean[Dyno.LOAD_BANDS], hasDash = new boolean[Dyno.LOAD_BANDS];
        for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) { solid[lb] = new Path(); dashed[lb] = new Path(); }
        for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) {
            boolean started = false;
            float prevX = 0, prevT = 0;
            for (int ri = 0; ri < Dyno.RPM_BANDS; ri++) {
                if (!dy.visible(ri, lb)) continue;
                float px = dynoX(px0, pw, Dyno.rpmAt(ri), xMax);
                float yt = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.torqueAvg(ri, lb) * tFactor / hiT));
                float yp = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.hpAvg(ri, lb) * pFactor / hiP));
                if (!started) {
                    solid[lb].moveTo(px, yp);
                    started = true;
                    hasSolid[lb] = true;
                } else {
                    solid[lb].lineTo(px, yp);
                    f1DashSegment(dashed[lb], prevX, prevT, px, yt, 8f, 5f);
                    hasDash[lb] = true;
                }
                prevX = px; prevT = yt;
            }
        }
        for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) {
            if (hasSolid[lb]) g.path(solid[lb], 4.2f, F1_BG);
            if (hasDash[lb]) g.path(dashed[lb], 4.2f, F1_BG);
        }
        for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) {
            int col = f1DynoColor(lb);
            if (hasSolid[lb]) g.path(solid[lb], 2.2f, col);
            if (hasDash[lb]) g.path(dashed[lb], 2.2f, col);
            for (int ri = 0; ri < Dyno.RPM_BANDS; ri++) {
                if (!dy.visible(ri, lb)) continue;
                float px = dynoX(px0, pw, Dyno.rpmAt(ri), xMax);
                float yt = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.torqueAvg(ri, lb) * tFactor / hiT));
                float yp = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.hpAvg(ri, lb) * pFactor / hiP));
                g.rect(px - 1.8f, yp - 1.8f, 3.6f, 3.6f, 0, col);
                g.rect(px - 1.8f, yt - 1.8f, 3.6f, 3.6f, 0, col);
            }
        }
        // 최대 마력·최대 토크 자리에 그 셀의 부하 밴드 색으로 동그라미
        if (!Float.isNaN(maxT)) {
            float pxp = dynoX(px0, pw, rpmP, xMax);
            float pyp = py1 - ph * Math.min(1f, Math.max(0f, maxP / hiP));
            f1DynoRing(pxp, pyp, f1DynoColor(maxPlb));
            float pxt = dynoX(px0, pw, rpmT, xMax);
            float pyt = py1 - ph * Math.min(1f, Math.max(0f, maxT / hiT));
            f1DynoRing(pxt, pyt, f1DynoColor(maxTlb));
        }
        // 방금 들어온 실시간 셀(최근 6초, hit>=3)의 평균 점 둘레를 흰 고리로 0.5초마다 반짝인다.
        int lri = dy.lastRpmIndex(), llb = dy.lastLoadBand();
        if (lri >= 0 && llb >= 0 && dy.visible(lri, llb)
            && now - dy.lastAt() <= Dyno.LIVE_HOLD_MS && ((now / 500L) & 1L) == 0) {
            float px = dynoX(px0, pw, Dyno.rpmAt(lri), xMax);
            float yt = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.torqueAvg(lri, llb) * tFactor / hiT));
            float yp = py1 - ph * Math.min(1f, Math.max(0f, (float) dy.hpAvg(lri, llb) * pFactor / hiP));
            f1DynoRing(px, yp, F1_INK);
            f1DynoRing(px, yt, F1_INK);
        }
    }

    /** 다이노 x축 끝 RPM: 4000을 넘는 밴드에 보이는 데이터가 있으면 그 밴드(4250·4500…), 없으면 4000. */
    private static int dynoXMax(Dyno dy) {
        int m = Dyno.RPM_LAST;
        for (int ri = Dyno.BASE_BANDS; ri < Dyno.RPM_BANDS; ri++) {
            for (int lb = 0; lb < Dyno.LOAD_BANDS; lb++) {
                if (dy.visible(ri, lb)) {
                    int r = Dyno.rpmAt(ri);
                    if (r > m) m = r;
                }
            }
        }
        return m;
    }

    /** 다이노 x 자리: 1000~rpmMax를 그래프 폭에 선형 대응. */
    private static float dynoX(float px0, float pw, float rpm, float rpmMax) {
        return px0 + pw * Math.min(1f, Math.max(0f, (rpm - Dyno.RPM_FIRST) / (rpmMax - Dyno.RPM_FIRST)));
    }

    /** 부하 밴드 색: L1 파랑 · L2 초록 · L3 주황 · L4 빨강. */
    private static int f1DynoColor(int lb) {
        return lb == 0 ? F1_DYNO_L1 : lb == 1 ? F1_DYNO_L2 : lb == 2 ? F1_DYNO_L3 : F1_DYNO_L4;
    }

    /** 직선 (x0,y0)-(x1,y1)을 on/off 길이의 점선 조각으로 out(Path)에 add. */
    private static void f1DashSegment(Path out, float x0, float y0, float x1, float y1, float on, float off) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        float ux = dx / len, uy = dy / len;
        for (float t = 0; t < len; t += on + off) {
            float e = Math.min(len, t + on);
            out.moveTo(x0 + ux * t, y0 + uy * t);
            out.lineTo(x0 + ux * e, y0 + uy * e);
        }
    }

    /** 최대점 동그라미: 1px 테두리 두 겹으로 2px 고리. */
    private void f1DynoRing(float cx, float cy, int col) {
        g.frame(cx - 7, cy - 7, 14, 14, 7, col);
        g.frame(cx - 6, cy - 6, 12, 12, 6, col);
    }

    /** 타이어 한 칸: 공기압(22px 굵게, 소수 1자리) + 온도(13px)를 cx 가운데로 맞춰 그린다. */
    private void f1TireCell(float cx, float y, int i) {
        double p = m.shown("tp" + i);
        String tp = Double.isNaN(p) ? Gx.NONE : Fmt.dec(p, 1);
        String tt = m.text("tt" + i);
        String ts = tt == null ? Gx.NONE : tt + "°";
        float pw = g.width(tp, 22, true), tw = g.width(ts, 13, false);
        float x = cx - (pw + 6 + tw) / 2;
        g.text(tp, x, y, 22, ink("tp" + i), true, Gx.LEFT, 999);
        g.text(ts, x + pw + 6, y, 13, F1_DIM, false, Gx.LEFT, 999);
    }

    /** 타이어 머리 요약: 평균 공기압과 편차(최대−최소) psi, 소수 1자리. 값이 없으면 빈 문자열. */
    private String f1TireSummary() {
        double mn = Double.NaN, mx = Double.NaN, sum = 0;
        int n = 0;
        for (int i = 0; i < 4; i++) {
            double v = m.shown("tp" + i);
            if (Double.isNaN(v)) continue;
            if (Double.isNaN(mn) || v < mn) mn = v;
            if (Double.isNaN(mx) || v > mx) mx = v;
            sum += v;
            n++;
        }
        if (n == 0) return "";
        return "평균 " + Fmt.dec(sum / n, 1) + " psi · 편차 " + Fmt.dec(mx - mn, 1);
    }

    /** 공기량 그래프 카드: 최근 60초 막대, 세로 눈금은 보이는 최대값에 맞춰 40/80/120/200/400 g/s 중에서 고른다. */
    private static final float[] F1_MAF_SCALES = {40f, 80f, 120f, 200f, 400f};

    private void f1MafGraph(float x, float y, float w, float h) {
        f1MafGraph(x, y, w, h, false);
    }

    /** 공기량 그래프. ticks=false면 min/max 라벨을 빼고 그 자리까지 그래프를 키운다(F1 2번 페이지). */
    private void f1MafGraph(float x, float y, float w, float h, boolean ticks) {
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        // F1 그래프 카드 네 개 공통 틀: 제목 12px 굵게(x+12, y+17) · 값 15px/단위 10px(오른쪽 x+w-12, y+18) · 그래프 y+22~h-3
        g.text("공기량", x + 12, y + (ticks ? 20 : 17), 12, F1_DIM, true, Gx.LEFT, 70);
        g.val(m.text("maf"), "g/s", x + w - 12, y + (ticks ? 22 : 18), 15, 10, F1_CYAN, Gx.RIGHT, 74);
        float gx0 = x + 12, gw = w - 24, gy0 = y + (ticks ? 27 : 22), gh = ticks ? h - 44 : h - 25;
        g.rect(gx0, gy0, gw, gh, 4, F1_TRACK);
        int n = f1MafN;
        float mx = Float.NaN;
        for (int i = 0; i < n; i++) {
            float v = f1MafHist[(f1MafHead - n + i + f1MafHist.length * 2) % f1MafHist.length];
            if (!Float.isNaN(v) && (Float.isNaN(mx) || v > mx)) mx = v;
        }
        float hi = 40f;
        if (!Float.isNaN(mx)) for (float sc : F1_MAF_SCALES) { hi = sc; if (sc >= mx * 1.1f) break; }
        if (n > 0) {
            float step = gw / f1MafHist.length;
            float bw = Math.max(1f, step - 0.4f);
            for (int i = 0; i < n; i++) {
                float v = f1MafHist[(f1MafHead - n + i + f1MafHist.length * 2) % f1MafHist.length];
                if (Float.isNaN(v)) continue;
                float c = Math.max(0f, Math.min(hi, v));
                float vy = gy0 + gh * (1 - c / hi);
                g.rect(gx0 + i * step, vy, bw, Math.max(1f, gy0 + gh - vy), 0, F1_CYAN);
            }
        }
        if (ticks) {
            g.text("0", gx0, y + h - 4, 10, F1_DIM, false, Gx.LEFT, 18);
            g.text(Fmt.dec(hi, 0), gx0 + gw, y + h - 4, 10, F1_DIM, false, Gx.RIGHT, 22);
        }
    }

    /** 차압 그래프 카드: 0~가변 눈금(max 60→20 단위→300 hPa) 최근 60초, 바닥에서 위로. 12-30 오후 최대 171.8 hPa. */
    private void f1DpGraphBox(float x, float y, float w, float h) {
        f1DpGraphBox(x, y, w, h, false);
    }

    /** 차압 그래프. ticks=false면 min/max 라벨을 빼고 그 자리까지 그래프를 키운다(F1 2번 페이지). */
    private void f1DpGraphBox(float x, float y, float w, float h, boolean ticks) {
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        double v = m.shown("dp");
        int col = Double.isNaN(v) ? F1_DIM : v >= 50 ? F1_RED : v >= 25 ? F1_AMBER : F1_CYAN;
        g.text("차압", x + 12, y + (ticks ? 20 : 17), 12, F1_DIM, true, Gx.LEFT, 70);
        g.val(m.text("dp"), "hPa", x + w - 12, y + (ticks ? 22 : 18), 15, 10, col, Gx.RIGHT, 110);
        float gx0 = x + 12, gw = w - 24, gy0 = y + (ticks ? 27 : 22), gh = ticks ? h - 44 : h - 25;
        g.rect(gx0, gy0, gw, gh, 4, F1_TRACK);
        float hi = f1Dp.max;
        int n = f1DpN;
        if (n > 0) {
            float step = gw / f1DpHist.length;
            float bw = Math.max(1.5f, step - 1f);
            for (int i = 0; i < n; i++) {
                float d = f1DpHist[(f1DpHead - n + i + f1DpHist.length * 2) % f1DpHist.length];
                if (Float.isNaN(d)) continue;
                float c = Math.max(0f, Math.min(hi, d));
                float vy = gy0 + gh * (1 - c / hi);
                int bc = c >= 50 ? F1_RED : c >= 25 ? F1_AMBER : F1_CYAN;
                g.rect(gx0 + i * step, vy, bw, Math.max(1.5f, gy0 + gh - vy), 0, bc);
            }
        }
        if (ticks) {
            g.text("0", gx0, y + h - 4, 10, F1_DIM, false, Gx.LEFT, 18);
            g.text(Fmt.dec(hi, 0), gx0 + gw, y + h - 4, 10, F1_DIM, false, Gx.RIGHT, 22);
        }
    }

    /**
     * 배터리 그래프 카드: 전압(V, 10~15 V 고정 눈금, 시안)과 전류(A, 지금 보이는 최근 값의 민~맥스, 노랑)를
     * 한 그래프에 두 선으로 겹쳐 그린다(최근 60초). 전류 눈금은 실측에 따라 바뀐다.
     */
    private void f1BatGraphBox(float x, float y, float w, float h) {
        f1BatGraphBox(x, y, w, h, false);
    }

    /** 배터리 그래프. ticks=false면 10/15 V 라벨을 빼고 그 자리까지 그래프를 키운다(F1 2번 페이지). */
    private void f1BatGraphBox(float x, float y, float w, float h, boolean ticks) {
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        g.text("배터리", x + 12, y + (ticks ? 20 : 17), 12, F1_DIM, true, Gx.LEFT, 70);
        g.val(m.text("bv"), "V", x + w - 112, y + (ticks ? 22 : 18), 15, 10, F1_CYAN, Gx.RIGHT, 60);
        g.val(m.text("ba"), "A", x + w - 12, y + (ticks ? 22 : 18), 15, 10, F1_AMBER, Gx.RIGHT, 60);
        float gx0 = x + 12, gw = w - 24, gy0 = y + (ticks ? 27 : 22), gh = ticks ? h - 44 : h - 25;
        g.rect(gx0, gy0, gw, gh, 4, F1_TRACK);
        int n = f1BatN;
        if (n <= 0) return;
        float step = gw / Math.max(1, f1BvHist.length - 1);
        // 전류 민~맥스(보이는 표본만)
        float cmin = Float.NaN, cmax = Float.NaN;
        for (int i = 0; i < n; i++) {
            float a = f1BaHist[(f1BatHead - n + i + f1BaHist.length * 2) % f1BaHist.length];
            if (Float.isNaN(a)) continue;
            if (Float.isNaN(cmin) || a < cmin) cmin = a;
            if (Float.isNaN(cmax) || a > cmax) cmax = a;
        }
        if (!Float.isNaN(cmin) && cmax - cmin < 1f) { cmin -= 1f; cmax += 1f; }
        // 전압: 10~15 V 고정
        Path pv = new Path(), pa = new Path();
        boolean sv = false, sa = false;
        for (int i = 0; i < n; i++) {
            int idx = (f1BatHead - n + i + f1BvHist.length * 2) % f1BvHist.length;
            float px = gx0 + i * step;
            float v = f1BvHist[idx];
            if (Float.isNaN(v)) sv = false;
            else {
                float c = Math.max(10f, Math.min(15f, v));
                float py = gy0 + gh * (1 - (c - 10f) / 5f);
                if (sv) pv.lineTo(px, py); else { pv.moveTo(px, py); sv = true; }
            }
            float a = f1BaHist[idx];
            if (Float.isNaN(a) || Float.isNaN(cmin)) sa = false;
            else {
                float c = Math.max(cmin, Math.min(cmax, a));
                float py = gy0 + gh * (1 - (c - cmin) / (cmax - cmin));
                if (sa) pa.lineTo(px, py); else { pa.moveTo(px, py); sa = true; }
            }
        }
        g.path(pv, 2f, F1_CYAN);
        if (!Float.isNaN(cmin)) g.path(pa, 2f, F1_AMBER);
        if (ticks) {
            g.text("10", gx0, y + h - 4, 10, F1_DIM, false, Gx.LEFT, 18);
            g.text("15 V", gx0 + gw, y + h - 4, 10, F1_DIM, false, Gx.RIGHT, 26);
        }
    }

    /** 상단 부제 자리에 표시하는 시계(HH:mm). */
    private static String f1ClockText() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        return String.format(java.util.Locale.US, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
    }

    /**
     * 드라이브 모드 이름: LGE IVI 0x84FA(GwHuPe00) 바이트7 상위 니블(drivingModeStateNew)의
     * GwHuPe00.DrivingModeStateNew 값. 0 COMFORT, 1 SPORT, 2 ECO, 3 SPORT+, 4 CUSTOM, 5 SMART,
     * 6 N MODE, 7 SNOW, 8 ECO+. 그 밖의 값(9~14 예약·고장, 15 무효)은 직전 유효값을 유지한다.
     * 한 번도 유효값을 못 받았으면 —. 칩에는 모드 이름만 쓴다("드라이브 " 접두어 없음).
     */
    private int f1DriveCode = -1;

    private String f1DriveLabel() {
        double d = m.shown("drive");
        if (!Double.isNaN(d)) {
            int c = (int) Math.round(d);
            if (c >= 0 && c <= 8) f1DriveCode = c;
        }
        switch (f1DriveCode) {
            case 0: return "COMFORT";
            case 1: return "SPORT";
            case 2: return "ECO";
            case 3: return "SPORT+";
            case 4: return "CUSTOM";
            case 5: return "SMART";
            case 6: return "N MODE";
            case 7: return "SNOW";
            case 8: return "ECO+";
            default: return Gx.NONE;
        }
    }

    /** F1 상단 날짜·요일: 2026-12-30 (수). */
    private static String f1DateText() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        String[] wd = {"일", "월", "화", "수", "목", "금", "토"};
        return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR),
            c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
            + " (" + wd[c.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ")";
    }

    /** 흡기/외기를 한 칸에 표시. */
    private void f1TileIO(float x, float y, float w, float h) {
        g.rect(x, y, w, h, 10, F1_PANEL);
        g.frame(x, y, w, h, 10, F1_EDGE);
        g.text("흡기/외기", x + 14, y + 24, 13, F1_DIM, false, Gx.LEFT, w - 24);
        String a = m.text("iat"), b = m.text("out");
        String v = (a == null ? Gx.NONE : a) + " / " + (b == null ? Gx.NONE : b);
        g.val(v, "°C", x + 14, y + 55, 26, 13, F1_CYAN, Gx.LEFT, w - 24);
    }

    /** 분사량: 순간 소모량(L/h)을 cc/분으로 환산(1 L = 1000 cc, 1 h = 60 min). 값이 없으면 null. */
    /** 분사량 숫자만(단위는 g.val로 작게). 값이 없으면 null(→ g.val이 "—"를 그림). */
    private String f1CcNum() {
        double flow = m.shown("flow");
        return Double.isNaN(flow) ? null : Fmt.dec(flow * 1000.0 / 60.0, 0);
    }

    /**
     * 부스트 그래프: −0.8~max bar(0 선 위/아래), 최근 30초를 막대로 그린다.
     * max는 평소 +0.5 bar, 넘으면 0.1 단위로 올라가고 1분 유지 뒤 역순으로 내려간다(`f1Boost`).
     */
    private void f1BoostGraph(float x, float y, float w, float h, double bv) {
        f1BoostGraph(x, y, w, h, bv, false);
    }

    private void f1BoostGraph(float x, float y, float w, float h, double bv, boolean ticks) {
        float hi = f1Boost.max / 10f;
        int col = Double.isNaN(bv) ? F1_DIM : bv >= 0 ? F1_AMBER : F1_CYAN;
        f1Graph(x, y, w, h, "BOOST", m.text("boost"), "bar", col, f1BoostHist, f1BoostN, f1BoostHead,
            -.8f, hi, true, 0, ticks);
    }

    /**
     * 최근 30초 막대 그래프 카드. signed=true면 lo~hi 범위에서 0 기준선 위/아래로(부스트),
     * 아니면 바닥에서 위로(차압) 그린다. mode: 0=부스트 색, 1=차압 색.
     */
    private void f1Graph(float x, float y, float w, float h, String title, String value, String unit, int valCol,
                         float[] hist, int n, int head, float lo, float hi, boolean signed, int mode) {
        f1Graph(x, y, w, h, title, value, unit, valCol, hist, n, head, lo, hi, signed, mode, false);
    }

    /** f1Graph 본체. ticks=false면 min/max 라벨을 빼고 그 자리까지 그래프를 키운다. */
    private void f1Graph(float x, float y, float w, float h, String title, String value, String unit, int valCol,
                         float[] hist, int n, int head, float lo, float hi, boolean signed, int mode, boolean ticks) {
        g.rect(x, y, w, h, 12, F1_PANEL);
        g.frame(x, y, w, h, 12, F1_EDGE);
        g.text(title, x + 12, y + (ticks ? 20 : 17), 12, F1_DIM, true, Gx.LEFT, 70);
        g.val(value, unit, x + w - 12, y + (ticks ? 22 : 18), 15, 10, valCol, Gx.RIGHT, 150);
        float gx0 = x + 12, gw = w - 24, gy0 = y + (ticks ? 27 : 22), gh = ticks ? h - 44 : h - 25;
        g.rect(gx0, gy0, gw, gh, 5, F1_TRACK);
        float baseY = signed ? gy0 + gh * (1 - (0 - lo) / (hi - lo)) : gy0 + gh;
        if (signed) g.rect(gx0, baseY - .5f, gw, 1, 0, F1_DIM);
        if (n > 0) {
            float step = gw / hist.length;
            float bw = Math.max(2f, step - 1.2f);
            for (int i = 0; i < n; i++) {
                float v = hist[(head - n + i + hist.length * 2) % hist.length];
                if (Float.isNaN(v)) continue;
                float c = Math.max(lo, Math.min(hi, v));
                float vy = gy0 + gh * (1 - (c - lo) / (hi - lo));
                float bx = gx0 + i * step;
                float top = Math.min(vy, baseY), bot = Math.max(vy, baseY);
                int bc = mode == 0 ? (c >= 0 ? F1_AMBER : F1_CYAN) : (c >= 50 ? F1_RED : c >= 25 ? F1_AMBER : F1_CYAN);
                g.rect(bx, top, bw, Math.max(1.5f, bot - top), 0, bc);
            }
        }
        if (ticks) {
            g.text(f1Tick(lo, signed), gx0, y + h - 3, 10, F1_DIM, false, Gx.LEFT, 46);
            g.text(f1Tick(hi, signed), gx0 + gw, y + h - 3, 10, F1_DIM, false, Gx.RIGHT, 46);
        }
    }

    /** 그래프 눈금 글자: 부스트처럼 소수 눈금이면 소수 1자리와 +/− 부호. */
    private static String f1Tick(float v, boolean signed) {
        if (!signed) return Fmt.dec(v, 0);
        if (v == 0f) return "0";
        return (v < 0 ? "−" : "+") + Fmt.dec(Math.abs(v), 1);
    }

    /** 맨 위 왼쪽 F1 버튼이 가는 다음 페이지: 게이지 → 추이(2) → 다이노(3) → 게이지. */
    private int f1NextPage() {
        if (tab == Theme.PAGE_F1_DRIVE) return Theme.PAGE_F1_TRACE;
        if (tab == Theme.PAGE_F1_TRACE) return Theme.PAGE_F1_DYNO;
        return Theme.PAGE_F1_DRIVE;
    }

    private void f1Top(String head, String sub) {
        g.rect(0, 0, W, 48, 0, F1_BG);
        g.rect(16, 10, 5, 28, 2, F1_RED);
        // 맨 위 왼쪽 F1: 누를 수 있는 버튼. 1번 페이지에서는 누르면 다음(F1 2번 그래프) 페이지로,
        // 2번 페이지에서는 누르면 1번 페이지로 돌아간다.
        boolean down = spot(24, 6, 64, 36, "tab:" + f1NextPage());
        if (down) g.rect(24, 6, 64, 36, 8, F1_PANEL);
        g.text(head, 30, 32, 22, F1_INK, true, Gx.LEFT, 120);
        float tw = g.text(sub, 96, 32, 16, F1_DIM, false, Gx.LEFT, 300);
        // 상단 시각 오른쪽에 년도·날짜·요일
        g.text(f1DateText(), 96 + tw + 8, 31, 12, F1_DIM, false, Gx.LEFT, 100);
        // 시프트 라이트 (가운데 왼쪽): 2500 부터 125 rpm 간격 6칸
        float rpm = (float) m.shown("rpm");
        for (int i = 0; i < 6; i++) {
            boolean on = !Float.isNaN(rpm) && rpm >= 2500 + i * 125;
            g.rect(244 + i * 30, 18, 26, 12, 3, on ? (i < 3 ? F1_AMBER : F1_RED) : F1_TRACK);
        }
        // 드라이브 모드 (SYSTEM OK 왼편)
        g.rect(428, 12, 104, 28, 14, F1_PANEL);
        g.frame(428, 12, 104, 28, 14, F1_EDGE);
        g.text(f1DriveLabel(), 480, 31, 13, F1_INK, true, Gx.CENTER, 92);
        // 재생 인디케이터 (설정 단추 왼쪽)
        boolean rg = m.shown("regen") > .5;
        g.rect(540, 12, 110, 28, 14, rg ? F1_RED : F1_PANEL);
        g.frame(540, 12, 110, 28, 14, rg ? F1_RED : F1_EDGE);
        g.text(rg ? "● DPF REGEN" : "● SYSTEM OK", 595, 31, 13, rg ? F1_INK : F1_GREEN, true, Gx.CENTER, 98);
    }

    /**
     * F1 원형 게이지 한 벌(1번·2번 페이지 공용): 카드 252×192(54..246)에 꽉 차게.
     * 원호 r=98·중심 y=162(위 여백 7), 제목 18px(y=116), 값 48px(y=202), 단위 13px(y=224).
     */
    private void f1Gauge(float cx, String title, String value, String unit, String lo, String hi, float frac) {
        f1ArcGauge(cx, 162, 98, 82, lo, hi, frac, new int[]{F1_CYAN, F1_AMBER, F1_RED});
        g.text(title, cx, 116, 18, F1_DIM, true, Gx.CENTER, 170);
        g.val(value, null, cx, 204, 48, 16, F1_INK, Gx.CENTER, 176);
        g.text(unit, cx, 227, 13, F1_DIM, false, Gx.CENTER, 170);
    }

    /** 원형 게이지. 48개 짧은 원호 조각으로 그리고, 바늘은 가는 선(g.path)으로 그린다. */
    private void f1ArcGauge(float cx, float cy, float r, float inner, String lo, String hi, float frac, int[] cols) {
        frac = Float.isNaN(frac) ? 0 : Math.max(0, Math.min(1, frac));
        int seg = 48;
        float bw = Math.max(5f, r * 0.055f);
        for (int i = 0; i < seg; i++) {
            double a = Math.toRadians(140 + i * 260.0 / (seg - 1));
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            boolean on = i <= Math.round(frac * (seg - 1));
            int col = on ? (i < seg * 0.60 ? cols[0] : i < seg * 0.84 ? cols[1] : cols[2]) : F1_TRACK;
            g.rect(x - bw / 2, y - bw / 2, bw, bw, bw / 2, col);
        }
        // 라벨(원호 양 끝 바깥쪽)
        double la = Math.toRadians(140), ra = Math.toRadians(40);
        float off = r + bw + 11;
        g.text(lo, cx + (float) Math.cos(la) * off, cy + (float) Math.sin(la) * off, 13, F1_DIM, false, Gx.CENTER, 46);
        g.text(hi, cx + (float) Math.cos(ra) * off, cy + (float) Math.sin(ra) * off, 13, F1_DIM, false, Gx.CENTER, 46);
        // 바늘: 원호의 1/3 지점(중심보다 위)에서 짧게. 가운데 숫자와 겹치지 않게 바깥 테두리 쪽에만 그린다.
        double na = Math.toRadians(140 + frac * 260);
        Path p = new Path();
        p.moveTo(cx + (float) Math.cos(na) * (r - inner * .25f), cy + (float) Math.sin(na) * (r - inner * .25f));
        p.lineTo(cx + (float) Math.cos(na) * (r - bw), cy + (float) Math.sin(na) * (r - bw));
        g.path(p, 2.5f, F1_INK);
        g.rect(cx - 5, cy - 5, 10, 10, 5, F1_INK);
        g.rect(cx - 2.5f, cy - 2.5f, 5, 5, 2.5f, F1_RED);
    }
    private double val(String id) { return m.shown(id); }
    private int coolCol() {
        double c = m.shown("cool");
        return Double.isNaN(c) ? F1_DIM : c < UiFx.COOL_LOW || c > UiFx.COOL_HIGH ? F1_RED : F1_CYAN;
    }
    private int sootCol() {
        double s = m.shown("soot");
        return Double.isNaN(s) ? F1_DIM : s >= UiFx.SOOT_TOP ? F1_RED : s >= UiFx.SOOT_WARM ? F1_AMBER : F1_GREEN;
    }
    private void f1Stat(float x, float y, String label, String v, String unit, int col) {
        g.text(label, x, y, 13, F1_DIM, false, Gx.LEFT, 150);
        g.val(v, unit, x, y + 30, 25, 14, col, Gx.LEFT, 170);
    }
    private void f1Tile(float x, float y, float w, float h, String label, String v, String unit, int col) {
        g.rect(x, y, w, h, 10, F1_PANEL);
        g.frame(x, y, w, h, 10, F1_EDGE);
        g.text(label, x + 14, y + 24, 13, F1_DIM, false, Gx.LEFT, w - 24);
        g.val(v, unit, x + 14, y + 55, 26, 14, col, Gx.LEFT, w - 24);
    }

    /** 주행거리·주행시간 2단 타일(엔진 부하 옆): 윗줄 주행거리, 아랫줄 주행시간. */
    private void f1TileTrip(float x, float y, float w, float h) {
        g.rect(x, y, w, h, 10, F1_PANEL);
        g.frame(x, y, w, h, 10, F1_EDGE);
        // 왼쪽: 주행정보(주행거리 / 주행시간) 2단
        float wl = w * 0.47f;
        f1TripRow(x, y + 25, wl, "주행거리", m.text("dist"), "km");
        f1TripRow(x, y + 51, wl, "주행시간", m.text("time"), null);
        // 오른쪽: 평균연비(위) / 소모연료량(아래) 2단
        float xr = x + wl + 4, wr = w - wl - 4;
        f1TripRow(xr, y + 25, wr, "평균연비", m.text("eco"), "km/L");
        f1TripRow(xr, y + 51, wr, "소모연료량", m.text("used"), "L");
    }

    /**
     * DPF·주행정보 카드 칸 하나: 라벨 한 줄(10px, 왼쪽) 위 / 값(22px) + 단위(11px) 아래.
     * 칸 폭은 값이 줄지 않게 잡는다(DPF 72·88·64, 주행정보 72·86·70).
     */
    private void f1KvStack(float x, float w, float labelY, float valueY, String label, String v, String unit, int col) {
        g.text(label, x, labelY, 10, F1_DIM, false, Gx.LEFT, w);
        g.val(v, unit, x, valueY, 22, 11, col, Gx.LEFT, w);
    }

    /**
     * F1 주행거리 글자: 100 km 미만은 기존처럼 소수 1자리(99.9), 100 km 이상은 소수점을 버리고 정수만(100.1→100).
     * 99.95 이상은 1자리로 반올림하면 100.0이 되므로 같은 규칙으로 정수 100을 쓴다.
     */
    static String f1DistText(double v) {
        if (Double.isNaN(v)) return null;
        double r = Math.round(v * 10) / 10.0;
        if (r >= 100) return Fmt.dec(Math.floor(r), 0);
        return Fmt.dec(r, 1);
    }

    private String f1DistNum() {
        return f1DistText(m.shown("dist"));
    }

    private void f1TripRow(float x, float cy, float w, String label, String v, String unit) {
        g.text(label, x + 12, cy, 10, F1_DIM, false, Gx.LEFT, 52);
        g.val(v, unit, x + w - 10, cy, 14, 9, F1_GREEN, Gx.RIGHT, w - 66);
    }

    /** null 값이면 단위 없이 "—"만. */
    private String vtxt(String id) {
        String s = m.text(id);
        return s == null ? Gx.NONE : s;
    }

    /** 시계 테마: 큰 시계 + 주행/DPF 요약 카드. 바탕 시계는 실제 시각 System.currentTimeMillis()를 쓴다. */
    private void clock() {
        long ms = System.currentTimeMillis();
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        int hh = c.get(java.util.Calendar.HOUR_OF_DAY), mm = c.get(java.util.Calendar.MINUTE), ss = c.get(java.util.Calendar.SECOND);
        String[] wd = {"일", "월", "화", "수", "목", "금", "토"};
        String time = String.format(java.util.Locale.US, "%02d:%02d", hh, mm);
        String sec = String.format(java.util.Locale.US, "%02d", ss);
        String date = String.format(java.util.Locale.US, "%04d년 %02d월 %02d일", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) + " (" + wd[c.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ")";
        // 시계 카드: 날짜·요일을 시각 앞(위)에 둔다
        g.rect(16, 12, 768, 184, 12, F1_PANEL);
        g.frame(16, 12, 768, 184, 12, F1_EDGE);
        g.text("CLOCK", 40, 42, 15, F1_RED, true, Gx.LEFT, 100);
        g.text(Theme.name(m.s.theme), 760, 42, 14, F1_DIM, false, Gx.RIGHT, 180);
        g.text(date, 40, 80, 20, F1_DIM, false, Gx.LEFT, 420);
        g.text(time, 40, 176, 104, F1_INK, true, Gx.LEFT, 380);
        g.text(sec, 470, 120, 56, F1_RED, true, Gx.LEFT, 70);
        g.text("초", 542, 120, 18, F1_DIM, false, Gx.LEFT, 40);
        // 주행 요약 카드
        g.rect(16, 206, 376, 154, 12, F1_PANEL);
        g.frame(16, 206, 376, 154, 12, F1_EDGE);
        g.text("주행 요약", 32, 234, 16, F1_RED, true, Gx.LEFT, 120);
        g.val(m.text("spd"), "km/h", 32, 296, 50, 16, F1_INK, Gx.LEFT, 180);
        g.text("기어 " + (m.gear() == null ? Gx.NONE : m.gear()), 210, 254, 24, F1_INK, true, Gx.LEFT, 170);
        g.text("RPM " + vtxt("rpm"), 210, 288, 17, F1_INK, false, Gx.LEFT, 170);
        g.text("냉각수 " + vtxt("cool") + " °C", 210, 314, 17, F1_DIM, false, Gx.LEFT, 170);
        g.text("부스트 " + vtxt("boost") + " bar", 32, 342, 17, F1_DIM, false, Gx.LEFT, 180);
        g.text("순간 " + vtxt("flow") + " L/h", 210, 342, 17, F1_DIM, false, Gx.LEFT, 170);
        // DPF 요약 카드
        g.rect(404, 206, 380, 154, 12, F1_PANEL);
        g.frame(404, 206, 380, 154, 12, F1_EDGE);
        g.text("DPF 요약", 420, 234, 16, F1_RED, true, Gx.LEFT, 120);
        double rg = m.shown("regen");
        g.val(m.text("soot"), "g", 420, 294, 44, 16, sootCol(), Gx.LEFT, 150);
        g.text(Double.isNaN(rg) ? "상태 없음" : rg > .5 ? "▲ 재생 중" : "재생 안 함", 580, 254, 20, rg > .5 ? F1_AMBER : F1_GREEN, true, Gx.LEFT, 190);
        g.text("DPF 온도 " + vtxt("dt") + " °C", 580, 288, 17, F1_INK, false, Gx.LEFT, 190);
        g.text("차압 " + vtxt("dp") + " hPa", 580, 314, 17, F1_DIM, false, Gx.LEFT, 190);
        g.text("재생 후 " + vtxt("km") + " km", 420, 342, 17, F1_DIM, false, Gx.LEFT, 150);
        g.text("흡기 " + vtxt("iat") + " °C", 580, 342, 17, F1_DIM, false, Gx.LEFT, 190);
    }
    // ---- DPF

    private void dpf() {
        Cfg sc = m.cfg.get("soot");
        double soot = m.shown("soot"), rg = m.shown("regen"), st = m.s.startG;
        boolean fx = m.s.uiFx;
        long now = SystemClock.elapsedRealtime();
        long dt = barAt <= 0 ? 100 : Math.max(30, Math.min(500, now - barAt));
        barAt = now;
        double norm = 100.0 / dt;
        double aBar = 1 - Math.exp(-dt / 144.0);
        double aGhost = 1 - Math.exp(-dt / 786.0);
        g.rect(16, 12, 418, 204, 6, Gx.PANEL);
        lab(sc.ok || sc.src.equals(Cfg.OFF) ? "DPF 잔량" : "DPF 잔량 (확인 전)", 32, 40, Gx.LEFT);
        g.val(m.text("soot"), "g", 32, 116, 84, 18, sc.ok && !m.dim("soot") ? Gx.INK : Gx.DIM, Gx.LEFT, 210);
        if (Double.isNaN(rg)) {
            g.text("재생 상태를", 418, 42, 22, Gx.INK, true, Gx.RIGHT, 180);
            g.text("읽을 수 없음", 418, 71, 22, Gx.INK, true, Gx.RIGHT, 180);
        } else if (rg > .5) {
            g.text("▲ 재생 중", 418, 42, 22, Gx.WARN, true, Gx.RIGHT, 180);
            g.text("가능하면 계속 주행하세요", 418, 66, 16, Gx.DIM, false, Gx.RIGHT, 190);
        } else g.text("재생 안 함", 418, 42, 22, Gx.INK, true, Gx.RIGHT, 180);
        g.rect(32, 152, 386, 18, 4, Gx.TRACK);
        float w = Double.isNaN(soot) ? 0 : (float) (Math.min(UiFx.SOOT_BAR, soot) / UiFx.SOOT_BAR * 386);
        if (w >= 8) {
            double sh = fx ? UiFx.sootHeat(soot) : 0;
            int sl = fx ? UiFx.sootLevel(soot) : UiFx.CALM;
            int sootCol = sl == UiFx.HOT ? Gx.ACCENT : sl == UiFx.WARM ? Gx.WARN : Gx.FILL;
            g.rect(32, 152, w, 18, 4, sootCol);
            if (fx && sh > 0) {
                float cap = 3 + (float) (UiFx.pulse(now) * 4 * sh);
                cap = Math.min(cap, w);
                g.rect(32 + w - cap, 152, cap, 18, 2, UiFx.mix(sootCol, 0xffffffff, .45));
            }
        }
        if (fx) {
            // 디젤 DPF는 16 g을 넘으면 재생을 시도한다(이례적으로 18 g). 그 기준선을 옅게 표시한다
            float rx = 32 + (float) (UiFx.SOOT_REGEN / UiFx.SOOT_BAR * 386);
            g.rect(rx - .75f, 145, 1.5f, 32, 0, Gx.EDGE);
            g.text("재생 시도 16g", rx + 4, 140, 13, Gx.DIM, false, Gx.LEFT, 100);
        }
        if (!Double.isNaN(st)) g.rect(32 + (float) (Math.min(UiFx.SOOT_BAR, st) / UiFx.SOOT_BAR * 386) - 1.5f, 145, 3, 32, 0, Gx.ACCENT);
        g.text("0", 32, 196, 16, Gx.DIM, false, Gx.LEFT, 40);
        g.text(Double.isNaN(st) ? "지난 재생 기록 없음" : "지난 재생 시작 " + Fmt.dec(st, 1) + " g", 418, 196, 16, Gx.DIM, false, Gx.RIGHT, 260);

        tile(444, 12, 165, 97, "DPF 온도", "dt", 38, 70);
        tile(619, 12, 165, 97, "DPF 차압", "dp", 38, 70);
        tile(444, 119, 165, 97, "재생 후 주행", "km", 38, 70);
        tile(619, 119, 165, 97, "흡기 온도", "iat", 38, 70);

        double b = m.shown("boost");
        double oldBoost = boostBar;
        boostBar = Double.isNaN(b) ? 0 : boostBar + (b - boostBar) * aBar;
        double db = (boostBar - oldBoost) * norm;
        boostGhost += (boostBar - boostGhost) * aGhost;
        double bh = fx ? UiFx.boostHeat(b) : 0;
        g.rect(16, 226, 768, 135, 6, Gx.PANEL);
        lab("부스트", 30, 268, Gx.LEFT);
        if (vacuum()) g.text("음압", 90, 268, 17, Gx.VAC, true, Gx.LEFT, 60);
        int bInk = Gx.INK;
        if (fx && !Double.isNaN(b)) {
            if (boostBar < 0) bInk = Gx.VAC;
            else if (bh >= UiFx.HOT_AT) bInk = Gx.ACCENT;
            else if (bh > 0) bInk = Gx.WARN;
        }
        g.val(m.text("boost"), "bar", 768, 271, 38, 18, bInk, Gx.RIGHT, 220);
        g.rect(30, 285, 738, 14, 0, Gx.TRACK);
        // 실차 최대 부스트 1.757 bar(12-30 오후 ED01 d[25]·100% 부하), 010B 1바이트 상한 1.53 bar, 최저 -0.44 bar
        // → 눈금을 −0.8~+2.0 bar로 맞춘다(v3.4.9, 이전 +1.6은 1.757을 잘랐다).
        float bLo = -0.8f, bHi = 2.0f, bSpan = bHi - bLo;
        float zero = 30 + 738 * (-bLo / bSpan), bx = 30 + (float) ((Math.max(bLo, Math.min(bHi, boostBar)) - bLo) / bSpan * 738);
        int bCol = Gx.FILL;
        if (!Double.isNaN(b)) {
            bCol = !fx ? (boostBar < 0 ? Gx.VAC : Gx.FILL) : boostBar < 0 ? Gx.VAC : bh >= UiFx.HOT_AT ? Gx.ACCENT : bh > 0 ? Gx.WARN : Gx.FILL;
        }
        if (fx) {
            // 잔상은 막대 색을 배경 쪽으로 어둡게 섞은 색
            float gx2 = 30 + (float) ((Math.max(bLo, Math.min(bHi, boostGhost)) - bLo) / bSpan * 738);
            if (Math.abs(gx2 - bx) > 3) g.rect(Math.min(bx, gx2), 285, Math.abs(gx2 - bx), 14, 0, UiFx.mix(bCol, Gx.BG, .55));
        }
        if (!Double.isNaN(b)) {
            g.rect(Math.min(zero, bx), 285, Math.abs(bx - zero), 14, 0, bCol);
            if (fx) {
                int bTrend = UiFx.trend(db, UiFx.BOOST_STEP);
                double bRate = UiFx.rate(db, UiFx.BOOST_FULL);
                float span = Math.abs(bx - zero);
                if (span >= 4) {
                    float cap = 3 + (bTrend != UiFx.FLAT ? 5 * (float) bRate : 0)
                        + (bh > 0 ? 4 * (float) (UiFx.pulse(now) * bh) : 0);
                    cap = Math.min(cap, span);
                    g.rect(boostBar < 0 ? bx : bx - cap, 285, cap, 14, 0, UiFx.mix(bCol, 0xffffffff, .45));
                }
            }
        }
        g.rect(zero - 1, 280, 2, 24, 0, Gx.INK);
        g.text("공기량", 30, 321, 15, Gx.DIM, false, Gx.LEFT, 70);
        g.val(m.text("maf"), "g/s", 108, 321, 18, 15, Gx.INK, Gx.LEFT, 140);
        g.text("−0.8", 30, 346, 16, Gx.DIM, false, Gx.LEFT, 50);
        g.text("0 (대기압)", zero, 346, 16, Gx.DIM, false, Gx.CENTER, 100);
        g.text("+0.8", 30 + 738 * (0.8f - bLo) / bSpan, 346, 16, Gx.DIM, false, Gx.CENTER, 50);
        g.text("+1.6", 30 + 738 * (1.6f - bLo) / bSpan, 346, 16, Gx.DIM, false, Gx.CENTER, 50);
        g.text("+2.0", 768, 346, 16, Gx.DIM, false, Gx.RIGHT, 50);
    }

    // ---- 에코

    private static int ecoColor(int lv) {
        if (lv == UiFx.ECO_TOP) return UiFx.mix(Gx.TRIP, 0xffffffff, .35);
        if (lv == UiFx.ECO_GOOD) return Gx.TRIP;
        if (lv == UiFx.ECO_LOW) return Gx.WARN;
        if (lv == UiFx.ECO_POOR) return Gx.ACCENT;
        return Gx.MUTE;
    }

    private void eco() {
        double flow = m.shown("flow"), spd = m.shown("spd"), avg = m.shown("eco"), cost = m.cost(), dist = m.fuelKm();
        boolean fx = m.s.uiFx, none = Double.isNaN(flow) || Double.isNaN(spd), idle = !none && spd < .5, cut = !none && !idle && flow < .05, rg = m.shown("regen") > .5, can = m.parked();
        double v = none || idle || cut ? Double.NaN : Math.min(99.9, spd / flow);
        boolean good = !Double.isNaN(v) && !Double.isNaN(avg) && v >= avg;
        int ecoLv = fx && !Double.isNaN(v) ? UiFx.ecoLevel(v, avg) : UiFx.ECO_NONE;
        int ecoCol = ecoColor(ecoLv);
        int ecoEdge = ecoLv == UiFx.ECO_TOP || ecoLv == UiFx.ECO_GOOD ? Gx.TRIP : ecoLv == UiFx.ECO_LOW ? Gx.WARN : ecoLv == UiFx.ECO_POOR ? Gx.ACCENT : 0;
        g.rect(16, 12, 452, 166, 6, Gx.PANEL);
        if (ecoEdge != 0) g.frame(16, 12, 452, 166, 6, ecoEdge);
        lab(idle ? "지금 소모량" : "지금 연비", 30, 38, Gx.LEFT);
        if (cut) g.text("연료 차단", 30, 108, 56, Gx.TRIP, true, Gx.LEFT, 240);
        else if (none) g.val(null, null, 30, 110, 60, 0, Gx.INK, Gx.LEFT, 240);
        else g.val(idle ? m.text("flow") : Fmt.dec(v, 1), idle ? "L/h" : "km/L", 30, 114, 84, 18, idle || ecoLv == UiFx.ECO_NONE ? Gx.INK : ecoCol, Gx.LEFT, 240);
        if (none) right2("연료 신호를", "받지 못함", Gx.INK);
        else if (rg) {
            g.text("▲ DPF 재생 중", 454, 42, 22, Gx.WARN, true, Gx.RIGHT, 180);
            g.text("연비가 낮게 나옵니다", 454, 66, 16, Gx.DIM, false, Gx.RIGHT, 180);
        } else if (idle) g.text("정차 중", 454, 42, 22, Gx.INK, true, Gx.RIGHT, 180);
        else if (cut) right2("기름을", "쓰지 않음", Gx.TRIP);
        else if (!Double.isNaN(avg)) g.text(good ? "평균보다 좋음" : "평균보다 낮음", 454, 42, 22, good ? Gx.TRIP : ecoEdge != 0 ? ecoEdge : Gx.INK, true, Gx.RIGHT, 180);
        float w = g.text("시동 후 평균", 30, 163, 17, Gx.DIM, false, Gx.LEFT, 200);
        g.val(m.text("eco"), "km/L", 30 + w + 8, 163, 22, 16, Gx.INK, Gx.LEFT, 200);

        boolean down = can && spot(478, 12, 306, 166, "price");
        g.rect(478, 12, 306, 166, 6, down ? Gx.KEY : Gx.PANEL);
        if (can) g.frame(478, 12, 306, 166, 6, Gx.EDGE);
        lab("이번 주행 기름값", 492, 38, Gx.LEFT);
        g.val(Double.isNaN(cost) ? null : Fmt.comma(Math.round(cost / 10) * 10), "원", 770, 97, Double.isNaN(cost) ? 44 : 60, 22, Gx.TRIP, Gx.RIGHT, 278);
        g.rect(492, 112, 278, 1, 0, Gx.LINE);
        lab("1 km에", 492, 136, Gx.LEFT);
        g.val(Double.isNaN(cost) || !(dist >= .1) ? null : Fmt.comma(Math.round(cost / dist)), "원", 492, 166, 26, 16, Gx.TRIP, Gx.LEFT, 130);
        lab(can ? "경유 1 L · 고치기" : "경유 1 L", 770, 136, Gx.RIGHT);
        g.val(Fmt.comma(m.s.price), "원", 770, 166, 26, 16, Gx.TRIP, Gx.RIGHT, 140);

        graph(avg);
    }

    private void right2(String a, String b, int col) {
        g.text(a, 454, 42, 22, col, true, Gx.RIGHT, 180);
        g.text(b, 454, 71, 22, col, true, Gx.RIGHT, 180);
    }

    private void graph(double avg) {
        boolean fx = m.s.uiFx;
        long now = SystemClock.elapsedRealtime();
        g.rect(16, 188, 768, 173, 6, Gx.PANEL);
        lab("최근 2분 연비 (km/L)", 30, 214, Gx.LEFT);
        boolean any = false, rg = false;
        for (int i = 0; i < Model.BINS; i++) {
            any |= !Float.isNaN(m.bins[i]);
            rg |= m.binRegen[i];
        }
        float x = 770;
        if (fx) {
            if (rg) x = legend(x, "DPF 재생", Gx.WARN, false);
            x = legend(x, "아주 낮음", Gx.ACCENT, false);
            x = legend(x, "평균 미만", Gx.WARN, false);
            x = legend(x, "평균 이상", Gx.TRIP, false);
            x = legend(x, "아주 좋음", UiFx.mix(Gx.TRIP, 0xffffffff, .35), false);
            legend(x, "시동 후 평균", Gx.INK, true);
        } else {
            if (rg) x = legend(x, "DPF 재생", Gx.WARN, false);
            x = legend(x, "낮음", Gx.MUTE, false);
            x = legend(x, "평균보다 좋음", Gx.TRIP, false);
            legend(x, "시동 후 평균", Gx.INK, true);
        }
        float x0 = 72, bw = 698 / 60f, top = 220, zero = top + 100;
        g.rect(x0, top + 10, 698, 1, 0, Gx.LINE);
        g.rect(x0, top + 55, 698, 1, 0, Gx.LINE);
        double avgY = Double.isNaN(avg) || !any ? Double.NaN : zero - Math.min(30, avg) * 3;
        if (!any) g.text("연료 신호를 받으면 그립니다", x0 + 349, top + 84, 16, Gx.DIM, false, Gx.CENTER, 400);
        if (fx && !Double.isNaN(avgY)) g.rect(x0, (float) avgY + 1.5f, 698, 1, 0, UiFx.mix(Gx.TRIP, Gx.BG, .45));
        for (int i = 0; i < Model.BINS; i++) {
            float v = m.bins[i];
            if (v > 0) {
                int lv = fx ? UiFx.ecoLevel(v, avg) : UiFx.ECO_NONE;
                int col = fx ? ecoColor(lv) : v >= avg ? Gx.TRIP : Gx.MUTE;
                float bh = v * 3, bx = x0 + i * bw + 1.3f, bwd = bw - 2.6f;
                g.rect(bx, zero - bh, bwd, bh, 1.5f, col);
                if (fx && lv != UiFx.ECO_NONE && bh > 1) {
                    int topCol = i == Model.BINS - 1
                        ? UiFx.mix(col, 0xffffffff, .2 + .45 * UiFx.pulse(now))
                        : UiFx.mix(col, 0xffffffff, .4);
                    g.rect(bx, zero - bh, bwd, Math.min(3f, bh), 1.5f, topCol);
                }
            }
            if (m.binRegen[i]) g.rect(x0 + i * bw, top + 104, bw + .5f, 5, 0, Gx.WARN);
        }
        g.rect(x0, zero, 698, 1, 0, Gx.MUTE);
        if (!Double.isNaN(avgY)) {
            g.rect(x0, (float) avgY - 1, 698, 2, 0, Gx.INK);
            g.text(Fmt.dec(avg, 1), 64, (float) avgY + 5.5f, 16, Gx.INK, true, Gx.RIGHT, 40);
        }
        if (!(avgY - top < 28)) g.text("30+", 64, top + 15.5f, 16, Gx.DIM, false, Gx.RIGHT, 40);
        if (!(avgY - top > 82)) g.text("0", 64, zero + 5.5f, 16, Gx.DIM, false, Gx.RIGHT, 40);
        g.text("2분 전", x0, 347, 16, Gx.DIM, false, Gx.LEFT, 90);
        g.text("1분 전", x0 + 349, 347, 16, Gx.DIM, false, Gx.CENTER, 90);
        g.text("지금", 770, 347, 16, Gx.DIM, false, Gx.RIGHT, 90);
    }

    private float legend(float x, String s, int col, boolean line) {
        float w = g.text(s, x, 213, 16, Gx.DIM, false, Gx.RIGHT, 200);
        if (line) g.rect(x - w - 24, 207, 18, 2, 0, col);
        else g.rect(x - w - 18, 201, 12, 12, 2, col);
        return x - w - (line ? 40 : 34);
    }

    // ---- 타이어·배터리

    private Path car, glass, wheels;

    private void tyre() {
        wheel(16, 12, 0);
        wheel(485, 12, 1);
        wheel(16, 138, 2);
        wheel(485, 138, 3);
        if (car == null) {
            car = new Path();
            car.moveTo(45, 34);
            car.quadTo(75, 8, 105, 34);
            car.lineTo(112, 90);
            car.lineTo(112, 190);
            car.quadTo(112, 236, 75, 238);
            car.quadTo(38, 236, 38, 190);
            car.lineTo(38, 90);
            car.close();
            glass = new Path();
            glass.moveTo(48, 92);
            glass.quadTo(75, 78, 102, 92);
            glass.lineTo(97, 118);
            glass.lineTo(53, 118);
            glass.close();
            glass.moveTo(54, 184);
            glass.lineTo(96, 184);
            glass.lineTo(101, 206);
            glass.quadTo(75, 214, 49, 206);
            glass.close();
        }
        g.c.save();
        g.c.translate(325, 8);
        g.path(car, 2, Gx.MUTE);
        g.path(glass, 2, Gx.MUTE);
        for (int i = 0; i < 4; i++) g.rect(i % 2 == 0 ? 26 : 114, i < 2 ? 52 : 168, 10, 40, 3, Gx.DIM);
        g.c.restore();

        g.rect(16, 264, 768, 97, 6, Gx.PANEL);
        g.text("배터리", 30, 288, 17, Gx.DIM, true, Gx.LEFT, 90);
        String[] n = {"전압", "전류", "잔량", "온도", "수명", "용량"}, id = {"bv", "ba", "bs", "bt", "bh", "bc"};
        for (int i = 0; i < 6; i++) {
            float x = 30 + i * 123.3f, in = i > 0 ? 12 : 0;
            if (i > 0) g.rect(x, 296, 1, 54, 0, Gx.LINE);
            lab(n[i], x + in, 312, Gx.LEFT);
            g.val(m.text(id[i]), Items.ALL.get(id[i]).unit, x + in, 343, 30, 16, ink(id[i]), Gx.LEFT, 106);
        }
    }

    /** TPMS는 시동 직후 센서가 보고할 때까지 1~2분 걸린다. 어댑터가 붙어 기다리는 동안 보여 줄 문구. */
    private boolean tpmsWaiting() {
        return core.obd.status().startsWith("연결됨");
    }

    private void wheel(float x, float y, int i) {
        String p = m.text("tp" + i), t = m.text("tt" + i);
        g.rect(x, y, 299, 116, 6, Gx.PANEL);
        if (p == null && t == null && tpmsWaiting()) {
            g.text("연결 중", x + 149.5f, y + 71, 28, Gx.DIM, true, Gx.CENTER, 260);
            return;
        }
        float pw = g.width(p == null ? Gx.NONE : p, 50, p != null) + (p == null ? 0 : g.width("psi", 18, false) + 4);
        float tw = g.width(t == null ? Gx.NONE : t, 50, true) + (t == null ? 0 : g.width("°C", 18, false) + 4), sw = g.width("/", 36, false);
        float l = x + 149.5f - (pw + tw + sw + 28) / 2, b = y + 76;
        g.val(p, "psi", l, b, 50, 18, ink("tp" + i), Gx.LEFT, 160);
        g.text("/", l + pw + 14, b, 36, Gx.MUTE, false, Gx.LEFT, 40);
        g.val(t, "°C", l + pw + sw + 28, b, 50, 18, ink("tt" + i), Gx.LEFT, 160);
    }

    private void head(String title, String s, boolean warn) {
        g.text(title, 16, 34, 20, Gx.INK, true, Gx.LEFT, 330);
        g.text(s, 784, 34, 16, warn ? Gx.WARN : Gx.DIM, false, Gx.RIGHT, 430);
    }

    private boolean blind() {
        return Double.isNaN(m.shown("spd"));
    }

    private String parkedNote() {
        return blind() ? "▲ 속도를 알 수 없습니다. 꼭 정차한 뒤 고치세요" : "출발하면 저장하지 않고 닫힙니다";
    }

    /** −, 값, + 한 줄. 값을 누르면 숫자판이 열린다. */
    private void step(float x, float y, float w, float side, String a, String amount, String v, String padKey, int f, float size) {
        key(x, y, side, 52, a + ":-" + amount, "−", f | BIG);
        float mw = w - side * 2 - 8;
        if (padKey == null) {
            g.rect(x + side + 4, y, mw, 52, 6, Gx.PANEL);
            g.text(v, x + w / 2, y + 33, size, Gx.INK, true, Gx.CENTER, mw - 8);
        } else key(x + side + 4, y, mw, 52, "pad:" + padKey, v, f | BOLD);
        key(x + w - side, y, side, 52, a + ":" + amount, "+", f | BIG);
    }

    private void foot(String reset) {
        key(16, 298, 150, 52, "reset", reset, 0);
        key(474, 298, 150, 52, "cancel", "취소", 0);
        key(634, 298, 150, 52, "save", "저장", GO);
    }

    // ---- 신호 확인

    private void signals() {
        boolean can = m.parked();
        float w = (768 - 42) / 8f;
        for (int i = 0; i < 7; i++) key(16 + i * (w + 6), 12, w, 48, "grp:" + i, i == LINK ? "연결" : Items.GROUPS[i], grp == i ? ON : 0);
        key(16 + 7 * (w + 6), 12, w, 48, "grp:" + SET, "설정", grp == SET ? ON : 0);
        if (grp == LINK) {
            link(can);
            return;
        }
        if (grp == SET) {
            settingsPage(can);
            return;
        }
        Item[] a = Items.BY_GROUP[grp];
        for (int i = 0; i < a.length; i++) row(a[i], 16 + i % 2 * 390, 68 + i / 2 * 55, can);
        String s = saved.length() > 0 ? "저장했습니다: " + saved : state();
        if (s == null) s = can ? "고칠 항목을 누르세요" : "정차하면 항목을 눌러 고칠 수 있습니다";
        int ok = 0, live = 0;
        for (Item i : Items.ALL.values()) {
            if (m.cfg.get(i.id).ok) ok++;
            if (!Double.isNaN(m.shown(i.id))) live++;
        }
        g.text(s, 16, 356, 17, s.startsWith("▲") ? Gx.WARN : Gx.DIM, false, Gx.LEFT, 520);
        lab((m.liveSignals() > 0 ? "기록 중 · " : "") + "수신 " + live + "/" + Items.ALL.size() + " · 확인 " + ok + "/" + Items.ALL.size(), 784, 356, Gx.RIGHT);
    }

    /** 신호가 안 올 때 어디까지 됐는지. 잘 오면 null. */
    private String state() {
        if (!core.link.up()) return "▲ 내비의 신호 서비스에 연결하지 못했습니다";
        if (!core.everReceived()) return "▲ 연결했지만 아직 온 신호가 없습니다. 시동 상태를 확인하세요";
        if (core.arriving() == 0) return "▲ 신호가 끊겼습니다. 시동 상태를 확인하세요";
        return core.noEngineSignal() ? "▲ " + NO_ENGINE : null;
    }

    private void row(Item i, float x, float y, boolean can) {
        Cfg c = m.cfg.get(i.id);
        Model.Val v = m.calc(i, c);
        Src sel = i.find(c.src);
        Src q = v.src != null ? v.src : sel;
        Cfg sc = q == sel || sel == null ? c : Cfg.fromSrc(i, q);
        boolean open = can && !i.diagOnly(), down = open && spot(x, y, 378, 52, "open:" + i.id);
        g.rect(x, y, 378, 52, 6, !open ? Gx.PANEL : down ? Gx.EDGE : Gx.CARD);
        if (open) g.frame(x, y, 378, 52, 6, Gx.EDGE);
        boolean odd = Model.odd(i, v.value);
        String s = Fmt.item(i, v.value);
        g.text(i.name + (c.ok ? " ✓" : ""), x + 12, y + 21, 18, Gx.DIM, false, Gx.LEFT, 190);
        g.val(s == null ? null : (odd ? "▲ " : "") + s, i.unit, x + 366, y + 22, 21, 16, m.dim(i.id) ? Gx.DIM : Gx.INK, Gx.RIGHT, 170);
        if (i.diagOnly()) {
            g.text("차에 물어봐야 나오는 값 · 이 버전에는 없음", x + 12, y + 43, 15, Gx.MUTE, false, Gx.LEFT, 354);
            return;
        }
        if (q == null) {
            g.text("사용 안 함", x + 12, y + 43, 15, Gx.DIM, false, Gx.LEFT, 354);
            return;
        }
        if (q.type == Src.APP) {
            g.text(q.how, x + 12, y + 43, 15, Gx.DIM, false, Gx.LEFT, 354);
            return;
        }
        boolean obd = Obd.has(q.can);
        if (obd) g.mono("OBD " + Obd.cmd(q.can), x + 12, y + 43, 15, Gx.DIM, false, Gx.LEFT);
        else g.mono("0x" + Integer.toHexString(q.can).toUpperCase(java.util.Locale.US), x + 12, y + 43, 15, Gx.DIM, false, Gx.LEFT);
        Model.Frame f = m.frame(q.can);
        boolean na = obd && core.obd.unavailable(q.can);
        boolean tp = (i.id.startsWith("tp") || i.id.startsWith("tt")) && tpmsWaiting();
        if (f == null) {
            g.text(na ? "미지원" : tp ? "연결 중" : "받은 값 없음", x + 366, y + 43, 15, Gx.DIM, false, Gx.RIGHT, 200);
            return;
        }
        int n = obd ? 6 : 8, need = Src.width(sc.rd);
        int start = obd ? Math.max(0, Math.min(sc.at - 2, f.d.length - n)) : 0;
        float bx = obd ? x + 112 : x + 82, step = obd ? 23 : 26;
        for (int k = 0; k < n && start + k < f.d.length; k++) {
            int idx = start + k;
            boolean use = idx >= sc.at && idx < sc.at + need;
            g.mono(Fmt.hex2(f.d[idx]), bx, y + 43, 15, use ? Gx.INK : Gx.DIM, use, Gx.LEFT);
            bx += step;
        }
        if (na) {
            g.text("미지원", x + 366, y + 43, 15, Gx.DIM, false, Gx.RIGHT, 60);
        } else {
            long age = m.now - f.t;
            g.text(age < 60000 ? Fmt.dec(age / 1000.0, 1) + "초" : age / 60000 + "분 전", x + 366, y + 43, 15, Gx.DIM, false, Gx.RIGHT, 60);
        }
    }

    /** OBD 어댑터를 찾아 고르는 화면. 이름이 아니라 사용자가 고른 MAC 주소를 기억한다. */
    private void obdPage() {
        boolean can = m.parked();
        String st = core.obd.status();
        g.text("OBD 어댑터", 16, 28, 20, Gx.INK, true, Gx.LEFT, 140);
        g.text(st, 784, 28, 16, st.startsWith("▲") ? Gx.WARN : Gx.DIM, false, Gx.RIGHT, 600);
        key(16, 38, 132, 40, "obdback", "← 연결", 0);
        key(156, 38, 184, 40, "obdscan", core.obd.discovering() ? "찾는 중…" : "주변 기기 찾기", can ? GO : OFF);
        key(348, 38, 130, 40, "obdforget", "선택 해제", can && (m.s.obdMac.length() > 0 || m.s.obdUsb.length() > 0) ? 0 : OFF);
        key(486, 38, 170, 40, "obdset", "블루투스 설정", can ? 0 : OFF);

        List<ObdLink.Dev> ds = core.obd.devices();
        if (ds.isEmpty()) {
            g.rect(16, 84, 768, 252, 6, Gx.PANEL);
            g.text(core.obd.discovering() ? "주변 블루투스 기기를 찾는 중입니다…" : "어댑터가 없습니다. 블루투스는 '주변 기기 찾기', USB는 꽂으면 여기에 뜹니다.",
                400, 180, 19, core.obd.discovering() ? Gx.INK : Gx.DIM, false, Gx.CENTER, 720);
            g.text("블루투스는 찾은 기기를 누르면 PIN(1234→0000)을 앱이 자동 입력해 연결합니다.", 400, 216, 16, Gx.DIM, false, Gx.CENTER, 720);
            g.text("USB OBD를 쓰려면 host 모드로 부팅하고 USB 권한 도우미(stinger_hook.sh)가 있어야 합니다.", 400, 246, 16, Gx.DIM, false, Gx.CENTER, 720);
            return;
        }
        int max = Math.min(6, ds.size());
        for (int i = 0; i < max; i++) {
            ObdLink.Dev d = ds.get(i);
            float y = 82 + i * 44;
            boolean usbDev = d.mac.startsWith("USB:");
            boolean cur = d.mac.equalsIgnoreCase(usbDev ? m.s.obdUsb : m.s.obdMac);
            boolean down = can && spot(16, y, 768, 40, "obddev:" + d.mac);
            g.rect(16, y, 768, 40, 6, down ? Gx.EDGE : cur ? Gx.CARD : Gx.PANEL);
            g.frame(16, y, 768, 40, 6, cur ? Gx.INK : Gx.EDGE);
            g.text(d.name, 30, y + 26, 18, Gx.INK, cur, Gx.LEFT, 330);
            g.mono(usbDev ? d.mac.substring(4) : d.mac, 380, y + 25, 15, Gx.DIM, false, Gx.LEFT);
            String tag = cur ? (st.startsWith("연결됨") ? "연결됨" : "선택됨") : usbDev ? "USB" : d.bonded ? "페어링됨" : "새 기기";
            g.text(tag, 770, y + 25, 16, cur ? Gx.TRIP : Gx.DIM, cur, Gx.RIGHT, 150);
        }
        String hint = ds.size() > max ? "기기가 더 있습니다 (" + (ds.size() - max) + "개). 블루투스 설정에서 고르세요." : "USB OBD 어댑터는 꽂으면 목록에 바로 뜹니다. 고른 기기의 주소를 기억합니다.";
        g.text(hint, 784, 362, 15, Gx.DIM, false, Gx.RIGHT, 760);
    }

    /** 연결 페이지: 신호 서비스·들어오는 메시지·안 오는 신호·OBD 어댑터 상태와 OBD 어댑터 연결. 설정은 설정 페이지에 따로 있다. */
    private void link(boolean can) {
        g.rect(16, 68, 468, 258, 6, Gx.PANEL);
        String[] n = {"신호 서비스", "들어오는 메시지", "안 오는 신호", "OBD 어댑터"};
        ArrayList<Integer> miss = core.missing();
        StringBuilder b = new StringBuilder();
        for (int c : miss) b.append(b.length() > 0 ? "  " : "").append("0x").append(Integer.toHexString(c).toUpperCase(java.util.Locale.US));
        String none = miss.isEmpty() ? "없음" : b.toString();
        int abs = core.absent();
        if (abs > 0) none += " (이 차에서 원래 안 오는 신호 " + abs + "개 제외)";
        float y = 94;
        String[] v = {core.link.up() ? "연결됨" : "▲ 연결하지 못함", core.arriving() + "종" + (core.everReceived() ? "" : " (한 번도 오지 않음)"), none, core.obd.status()};
        for (int i = 0; i < n.length; i++) {
            lab(n[i], 30, y, Gx.LEFT);
            if (i == 2) y = g.wrap(v[i], 176, y, 17, 25, Gx.INK, 294) + 28;
            else {
                g.text(v[i], 176, y, i == 3 ? 16 : 18, v[i].startsWith("▲") ? Gx.WARN : Gx.INK, true, Gx.LEFT, 294);
                y += 30;
            }
        }
        key(496, 68, 288, 42, "obd", "OBD 어댑터", can ? GO : OFF);
        g.text("블루투스 어댑터를 찾아 고르고 연결합니다", 498, 126, 14, Gx.DIM, false, Gx.LEFT, 286);
        g.text("신호 기록·주행 기록·자동 화면 같은 설정은", 498, 150, 14, Gx.DIM, false, Gx.LEFT, 286);
        g.text("위쪽 \"설정\" 단추에서 바꿉니다", 498, 172, 14, Gx.DIM, false, Gx.LEFT, 286);
        noteLines();
    }

    /** 설정 페이지(공통 화면의 8번째 '설정'): 화면 테마·UI 강화·자동 화면·주행 기록·기록 복사·버전. */
    private void settingsPage(boolean can) {
        g.rect(16, 68, 468, 258, 6, Gx.PANEL);
        String[] n = {"화면 테마", "UI 강화", "자동 화면", "주행 기록", "신호 기록", "버전"};
        String[] v = {Theme.name(m.s.theme), m.s.uiFx ? "켜짐" : "꺼짐", m.s.autoShow ? "켜짐" : "꺼짐",
            driveState(core.drive), core.rec.files + "개 · " + Fmt.dec(core.rec.bytes / 1048576.0, 1) + " MB", VERSION};
        float y = 94;
        for (int i = 0; i < n.length; i++) {
            lab(n[i], 30, y, Gx.LEFT);
            g.text(v[i], 176, y, 18, Gx.INK, true, Gx.LEFT, 294);
            y += 32;
        }
        key(496, 68, 288, 42, "theme", "화면 테마 바꾸기", can ? GO : OFF);
        g.text("누를 때마다 분석 → F1 → 시계 순환", 498, 126, 14, Gx.DIM, false, Gx.LEFT, 286);
        key(496, 132, 288, 42, "fx", m.s.uiFx ? "UI 강화 끄기" : "UI 강화 켜기", can ? (m.s.uiFx ? ON : 0) : OFF);
        g.text("바·숫자 강조", 498, 190, 14, m.s.uiFx ? Gx.TRIP : Gx.DIM, false, Gx.LEFT, 286);
        key(496, 196, 288, 42, "autoshow", m.s.autoShow ? "자동 화면 끄기" : "자동 화면 켜기", can ? (m.s.autoShow ? ON : 0) : OFF);
        g.text("10초 뒤 5초마다 주행·DPF 순환 (" + Theme.name(m.s.theme) + ")", 498, 254, 14, m.s.autoShow ? Gx.TRIP : Gx.DIM, false, Gx.LEFT, 286);
        key(496, 264, 140, 42, "log", m.s.log ? "주행 기록 끄기" : "주행 기록 켜기", can ? (m.s.log ? ON : 0) : OFF);
        key(644, 264, 140, 42, "export", "기록 복사", can ? 0 : OFF);
        g.text("2초마다 기록", 498, 322, 14, Gx.DIM, false, Gx.LEFT, 132);
        String sd = core.rec.sdState();
        g.text(sd, 646, 322, 14, sd.startsWith("SD 기록됨") ? Gx.TRIP : sd.contains("없음") ? Gx.WARN : Gx.DIM, false, Gx.LEFT, 138);
        noteLines();
    }

    /** 화면 맨 아래 안내·상태 줄(연결·설정 페이지 공통). */
    private void noteLines() {
        String st = note.length() > 0 ? null : state();
        if (st != null) g.text(st, 16, 351, 17, Gx.WARN, false, Gx.LEFT, 768);
        int n2 = note.indexOf('\n');
        g.text(n2 < 0 ? note : note.substring(0, n2), 16, n2 < 0 ? 351 : 345, 17, Gx.INK, false, Gx.LEFT, 768);
        if (n2 >= 0) g.text(note.substring(n2 + 1), 16, 366, 15, Gx.DIM, false, Gx.LEFT, 768);
    }

    private String driveState(DriveLog d) {
        if (!m.s.log) return "꺼짐";
        if (d.failed) return "▲ 저장하지 못함";
        return d.files + "개 · " + Fmt.dec(d.bytes / 1048576.0, 1) + " MB · GPS " + (d.gps(m.now) ? "수신 중" : "없음");
    }

    // ---- 값 수정

    private void edit() {
        Item i = ed.i;
        Cfg c = ed.c;
        Src q = i.find(c.src);
        Model.Val v = m.calc(i, c);
        if (i.kind == Item.LEFT && !Double.isNaN(ed.left)) v.value = ed.left;
        if (i.kind == Item.SINCE && ed.km >= 0) v.value = ed.km;
        boolean odd = Model.odd(i, v.value), app = q != null && q.type == Src.APP, free = q != null && !app;
        Model.Frame f = free ? m.frame(q.can) : null;
        head(i.name + " 수정", parkedNote(), blind());

        lab("가져올 곳", 16, 82, Gx.LEFT);
        int n = 1;
        for (Src s : i.src) if (s.type != Src.DIAG) n++;
        float w = (426 - (n - 1) * 6) / n, x = 100;
        for (Src s : i.src) {
            if (s.type == Src.DIAG) continue;
            key(x, 50, w, 52, "src:" + s.key, s.label, s.key.equals(c.src) ? ON : 0);
            x += w + 6;
        }
        key(x, 50, w, 52, "src:off", "사용 안 함", q == null ? ON : 0);

        if (q == null) g.wrap("이 값은 화면에 —로 나옵니다.", 16, 142, 17, 25, Gx.DIM, 500);
        else if (q.text != null) g.wrap(q.text, 16, 142, 17, 25, Gx.DIM, 500);
        else {
            lab("읽을 자리", 16, 144, Gx.LEFT);
            int need = Src.width(c.rd);
            for (int k = 0; k < 8; k++) {
                boolean on = k >= c.at && k < c.at + need;
                key2(100 + k * 54, 112, 48, 52, "at:" + k, "b" + k, f != null && k < f.d.length ? "" + (f.d[k] & 255) : Gx.NONE, on ? ON : 0);
            }
            lab("읽는 방법", 16, 206, Gx.LEFT);
            for (int k = 0; k < 6; k++) key2(100 + k * 72, 174, 66, 52, "rd:" + k, Src.READ[k][0], Src.READ[k][1], c.rd == k ? ON : 0);
        }

        if (i.kind == Item.SINCE) {
            keyLR(16, 236, 250, 52, "pad:km", "지금 거리", Double.isNaN(since()) ? Gx.NONE : Fmt.dec(since(), 0) + " km", !app || m.s.lastOdo < 0 ? OFF : 0);
            keyLR(276, 236, 250, 52, "pad:start", "지난 재생 시작", Double.isNaN(start()) ? Gx.NONE : Fmt.dec(start(), 1) + " g", 0);
        } else if (i.kind == Item.LEFT && app) {
            keyLR(16, 236, 250, 52, "full", "가득 넣음", Fmt.dec(Items.TANK, 0) + " L", 0);
            keyLR(276, 236, 250, 52, "pad:left", "지금 남은 양", Double.isNaN(left()) ? Gx.NONE : Fmt.dec(left(), 1) + " L", 0);
        } else if (i.kind == Item.SELECT && free) {
            lab(i.ask, 16, 268, Gx.LEFT);
            for (int k = 0; k < 4; k++) key(100 + k * 108, 236, 102, 52, "on:" + k, "" + k, c.on == k ? ON : 0);
        } else if (i.kind == Item.LEVER && free) {
            lab("지금 위치", 16, 268, Gx.LEFT);
            for (int k = 0; k < 4; k++)
                key2(100 + k * 108, 236, 102, 52, "lev:" + k, "" + Cfg.LEVERS.charAt(k), c.map[k] < 0 ? Gx.NONE : "" + c.map[k], !v.ok ? OFF : v.value == k ? ON : 0);
        } else if (free) {
            double ms = c.mul >= 10 ? .1 : c.mul >= 1 ? .01 : c.mul >= .1 ? .005 : .0005;
            double as = Math.abs(c.add) >= 200 || i.id.equals("rpm") ? 1 : i.id.equals("flow") ? .1 : .5;
            lab("곱하기", 16, 268, Gx.LEFT);
            step(100, 236, 180, 48, "mul", plain(ms), Fmt.num(c.mul), "mul", 0, 18);
            g.text("더하기", 313, 268, 17, Gx.DIM, false, Gx.CENTER, 60);
            step(346, 236, 180, 48, "add", plain(as), Fmt.num(c.add), "add", 0, 18);
        }
        result(i, c, q, v, f, odd);
        foot("처음 값으로");
    }

    private void result(Item i, Cfg c, Src q, Model.Val v, Model.Frame f, boolean odd) {
        g.rect(540, 50, 244, 238, 6, Gx.PANEL);
        String top, more = null;
        if (q == null) top = "사용하지 않음";
        else if (q.type == Src.APP) top = q.how;
        else if (v.src != null && v.src != q) top = f == null || m.now - f.t > Model.SLOW_MS ? "받은 값 없음" : "지금은 값이 없음";
        else if (!v.ok) top = f == null || m.now - f.t > Model.SLOW_MS ? "받은 값 없음" : "지금은 값이 없음";
        else if (i.kind == Item.SELECT || i.kind == Item.LEVER) top = "받은 값 " + v.raw;
        else {
            top = Fmt.num(Math.rint(v.in * 100) / 100) + " × " + Fmt.num(c.mul) + (c.add == 0 ? "" : (c.add < 0 ? " − " : " + ") + Fmt.num(Math.abs(c.add)));
            if (q.gauge) more = "− 대기압 " + Fmt.dec(m.baro(), 0) + ", ÷ 1000";
        }
        float y = 78;
        g.text(top, 662, y, 17, Gx.DIM, false, Gx.CENTER, 224);
        if (more != null) g.text(more, 662, y += 24, 17, Gx.DIM, false, Gx.CENTER, 224);
        String s = Fmt.item(i, v.value);
        if (s != null) g.text("= " + s + " " + i.unit, 662, y += 24, 17, Gx.INK, true, Gx.CENTER, 224);
        else if (v.ok) g.text("= 맞는 값 없음", 662, y += 24, 17, Gx.DIM, false, Gx.CENTER, 224);
        if (odd) g.text("▲ 나올 수 없는 값", 662, y + 24, 17, Gx.WARN, false, Gx.CENTER, 224);

        if (i.id.equals("soot") || i.id.equals("regen") || i.id.equals("km")) {
            boolean soot = i.id.equals("soot"), rg = (i.id.equals("regen") ? odd ? Double.NaN : v.value : m.shown("regen")) > .5;
            String km = i.id.equals("km") ? odd ? null : s : m.text("km");
            DpfWindow.paint(g, m, 570, 148, soot ? odd ? null : s : m.text("soot"), soot ? c.ok : m.cfg.get("soot").ok, false, rg, km, 255);
        } else {
            g.text(i.name, 662, 166, 17, Gx.DIM, false, Gx.CENTER, 224);
            g.val(odd ? null : s, i.unit, 662, 209, 42, 18, Gx.INK, Gx.CENTER, 220);
        }
        key(552, 228, 220, 48, "ok", c.ok ? "✓ 확인됨" : "값이 맞으면 누르기", c.ok ? ON : s == null || odd ? OFF : 0);
    }

    private void padView() {
        String f = pad.f, title, help, u = "";
        if (f.equals("mul")) {
            title = ed.i.name + " · 곱하는 수";
            help = "받은 값에 곱합니다. 처음 값은 " + Fmt.num(ed.i.find(ed.c.src).mul) + "입니다.";
        } else if (f.equals("add")) {
            title = ed.i.name + " · 더하는 수";
            help = "곱한 뒤에 더합니다. 빼려면 +/−를 누릅니다. 처음 값은 " + Fmt.num(ed.i.find(ed.c.src).add) + "입니다.";
        } else if (f.equals("km")) {
            title = "재생 후 주행거리";
            help = "Torque에서 본 거리를 넣으면 거기서부터 이어서 셉니다.";
            u = "km";
        } else if (f.equals("start")) {
            title = "지난 재생이 시작된 양";
            help = "DPF 화면 막대의 빨간 눈금 위치입니다. 다음 재생이 시작되면 앱이 새로 기록합니다.";
            u = "g";
        } else if (f.equals("left")) {
            title = "지금 남은 양";
            help = "계기판 눈금을 보고 넣습니다. 그다음부터 쓴 만큼 앱이 뺍니다.";
            u = "L";
        } else {
            title = "경유 1 L 값";
            help = "주유한 값을 넣습니다. 이번 주행 기름값도 새 값으로 다시 계산합니다.";
            u = "원";
        }
        boolean ok = padOk();
        g.text(title, 16, 34, 20, Gx.INK, true, Gx.LEFT, 376);
        float y = g.wrap(help, 16, 61, 16, 23, Gx.DIM, 376);
        if (blind()) g.wrap("▲ 속도를 알 수 없습니다. 꼭 정차한 뒤 고치세요", 16, y + 23, 16, 23, Gx.WARN, 376);
        g.rect(16, 140, 376, 72, 6, Gx.PANEL);
        g.frame(16, 140, 376, 72, 6, Gx.EDGE);
        g.val(pad.s.length() == 0 ? null : pad.s.replace('-', '−'), u, 32, 191, 44, 18, Gx.INK, Gx.LEFT, 344);
        if (!ok && pad.s.length() > 0) g.text(range(padLo()) + "~" + range(padHi()) + " 사이로 넣으세요", 16, 233, 17, Gx.WARN, false, Gx.LEFT, 376);
        if (f.equals("add")) key(16, 242, 376, 50, "d:s", "+/− 부호 바꾸기", 0);
        key(16, 301, 183, 60, "padx", "취소", 0);
        key(209, 301, 183, 60, "padok", "입력", ok ? GO : OFF);
        String[] k = {"1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "b"};
        for (int i = 0; i < 12; i++)
            key(412 + i % 3 * 126.67f, 12 + i / 3 * 89.25f, 118.67f, 81.25f, "d:" + k[i], i == 11 ? "←" : k[i], (i == 9 && whole() ? OFF : 0) | BIG);
    }

    private static int maxAt(Cfg c, Src q) {
        if (q != null && Obd.has(q.can)) return 63;
        return Math.max(0, 7 - (Src.width(c.rd) - 1));
    }

    private static String range(double v) {
        return Math.abs(v) >= 1000 ? Fmt.comma(Math.round(v)) : Fmt.num(v);
    }
}
