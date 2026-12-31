package com.stinger.dashboard.core;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/** 받은 신호를 값으로 바꾸고, 이번 주행·재생·연료를 쌓는다. 한 스레드에서만 쓴다. 안드로이드 클래스를 쓰지 않아 PC에서 시험한다. */
public final class Model {
    public static final long FAST_MS = 2500, DIM_MS = 30000, SLOW_MS = 60000;
    /** 엔진 신호가 이만큼 끊겼다 돌아오면 시동을 새로 건 것으로 본다. */
    static final long NEW_TRIP_MS = 60000;
    /** 신호는 오는데 엔진이 이만큼 멈춰 있으면 다음 시동부터 새 주행이다. 신호 대기 때의 자동 정지보다 길게 잡았다. */
    static final long OFF_MS = 300000;
    /** 재생 표시가 이만큼 꺼져 있어야 끝난 것으로 본다. 재생 중에 12초쯤 꺼졌다 켜진 기록이 있다(i30). */
    static final long REGEN_END_MS = 60000;
    static final long REGEN_MIN_MS = 60000;
    /** 엔진이 도는 채로 이만큼 꺼져 있으면, 시동을 끄느라 표시가 없어진 것은 아니다. */
    static final long REGEN_SURE_MS = 5000;
    static final long SAVE_MS = 30000;
    public static final int BINS = 60;
    static final long BIN_MS = 2000;
    public static final double ECO_TOP = 30;

    public static final class Frame {
        public byte[] d;
        public long t;
        public int n;
    }

    /** 계산 결과. value가 NaN이면 값 없음, ok가 false면 쓸 수 있는 원본이 없음. raw는 부호 있는 값일 수 있다. */
    public static final class Val {
        /** 곱하기 전의 수. 정해진 식은 소수일 수 있다. */
        public double in = Double.NaN;
        public Src src;
        public int raw = -1;
        public boolean ok;
        public double value = Double.NaN;
        public long age = -1;
    }
    /** 읽을 자리가 응답 밖이거나 없을 때 Model.read가 돌려주는 값. */
    static final int NO_RAW = Integer.MIN_VALUE;
    /** 22C00B 빈 응답이 와도 최근 이 시간 안에 받은 바퀴별 압력·온도를 지킨다. */
    public static final long TPMS_KEEP_MS = 600000;

    public State s = new State();
    public Map<String, Cfg> cfg = new LinkedHashMap<String, Cfg>();
    public Maint[] maint = Maint.all();
    /** 연도×12 + 월(0~11). 시계를 믿을 수 없으면 0. */
    public int month;
    public long now;
    /** 저장할 것이 있으면 true. 저장하는 쪽이 내린다. */
    public boolean save;
    /** 기록 파일에 남길 사건. */
    public final StringBuilder events = new StringBuilder();

    private final Map<Integer, Frame> frames = new HashMap<Integer, Frame>();
    private long lastTick = -1, lastSave = -1, flowT = -1, spdT = -1, odoT = -1;
    private double flowRaw = Double.NaN, flowV, spdV = Double.NaN;
    /** 연료 잔량 원본(0.5 L 단위) 최근 5개와 거른 값. 주행 중 출렁임을 줄인다. */
    private final double[] fuelHist = new double[5];
    private int fuelN;
    private double fuelOut = Double.NaN;
    private long fuelAt = -1;
    private boolean wasAlive;
    private long regenSeen = -1, regenLast = -1;
    private double regenOff;
    private int regenOffOdo = -1;

    /** 최근 2분. 오래된 것부터이고 NaN은 신호 없음. */
    public final float[] bins = new float[BINS];
    public final boolean[] binRegen = new boolean[BINS];
    private long binAt = -1;
    private double binKm, binL, binSpdH, binFlowH;
    private boolean binRg;

    public Model() {
        for (Item i : Items.ALL.values()) cfg.put(i.id, Cfg.def(i));
        java.util.Arrays.fill(bins, Float.NaN);
    }

    // ---- 저장

    public Properties save() {
        Properties p = new Properties();
        p.setProperty("format", "7");
        s.save(p);
        for (Map.Entry<String, Cfg> e : cfg.entrySet()) e.getValue().save(p, e.getKey());
        for (Maint m : maint) p.setProperty("m." + m.id, m.every + "|" + m.months + "|" + m.last + "|" + m.at);
        return p;
    }

    public void load(Properties p) {
        s = State.load(p);
        for (Item i : Items.ALL.values()) cfg.put(i.id, Cfg.load(p, i));
        if (!"7".equals(p.getProperty("format"))) migrate();
        maint = Maint.all();
        for (Maint m : maint) {
            String v = p.getProperty("m." + m.id);
            if (v == null) continue;
            try {
                String[] a = v.split("\\|");
                int e = Integer.parseInt(a[0]), mo = Integer.parseInt(a[1]), l = Integer.parseInt(a[2]), at = Integer.parseInt(a[3]);
                m.every = Cfg.clamp(e, 0, 300000);
                m.months = Cfg.clamp(mo, 0, 240);
                m.last = l;
                m.at = at;
            } catch (RuntimeException e) {
                // 처음 값으로 둔다
            }
        }
        resetRuntime();
    }

    /** 저장 상태를 읽거나 시간 기준이 바뀔 때, 순간값·적분 캐시를 모두 버린다. */
    private void resetRuntime() {
        frames.clear();
        lastTick = lastSave = -1;
        flowT = spdT = odoT = -1;
        flowRaw = spdV = Double.NaN;
        fuelN = 0;
        fuelOut = Double.NaN;
        fuelAt = -1;
        java.util.Arrays.fill(fuelHist, 0);
        wasAlive = false;
        regenSeen = regenLast = -1;
        regenOff = 0;
        regenOffOdo = -1;
        binAt = -1;
        java.util.Arrays.fill(bins, Float.NaN);
        java.util.Arrays.fill(binRegen, false);
        binKm = binL = binSpdH = binFlowH = 0;
        binRg = false;
        now = 0;
        save = false;
        events.setLength(0);
    }

    /**
     * 예전 저장 파일에서 손대지 않은 처음 출처는 새 기본 출처로 바꾼다.
     * 사용자가 확인했거나 값을 고친 항목은 그대로 둔다. 레버처럼 1.2에서 출처를 한 번 옮긴 것도 여기서 처리한다.
     * format 4(v1.7): 대기압 기본 출처가 22ED01에서 표준 0133으로 바뀐다.
     * format 5(v2.9): 기본 출처가 OBD(블루투스/USB)에서 내비로 직접 들어오는 CAN 신호로 바뀐다
     * (rpm·냉각수·미션오일·부스트·기어·락업·소모량·재생·흡기온·타이어압·배터리·대기압·엔진오일).
     * format 6(v3.0): 위 항목의 기본 출처를 다시 OBD로 되돌린다. eco의 0x5D7은 별도 항목(avg)이 되어 앱 계산으로 돌아간다.
     * format 7(v3.2): 22ED27의 b6~b8이 0xFF라 전압·전류·온도를 b32~b37의 16-bit 블록에서 읽는다.
     *   손대지 않은 v3.1 기본 설정(전압 b7·전류 b6·온도 b8, U8)만 새 자리로 옮긴다.
     */
    private void migrate() {
        for (Item i : Items.ALL.values()) {
            Cfg c = cfg.get(i.id);
            if (c == null || c.ok || Cfg.OFF.equals(c.src) || i.src[0].key.equals(c.src)) continue;
            Src old = i.find(c.src);
            if (old == null) continue;
            Cfg d = Cfg.fromSrc(i, old);
            if (c.same(d)) {
                cfg.put(i.id, Cfg.def(i));
                save = true;
            }
        }
        migrateBattery("bv", 7, Src.U8, .05, 6);
        migrateBattery("ba", 6, Src.U8, .1, 0);
        migrateBattery("bt", 8, Src.U8, .5, -40);
    }

    /** v3.1 이하의 손대지 않은 22ED27 전압·전류·온도 기본 설정만 새 16-bit 자리로 바꾼다. */
    private void migrateBattery(String id, int at, int rd, double mul, double add) {
        Cfg c = cfg.get(id);
        if (c == null || c.ok || !"obd:22ED27".equals(c.src)
            || c.at != at || c.rd != rd || c.mul != mul || c.add != add) return;
        cfg.put(id, Cfg.def(Items.ALL.get(id)));
        save = true;
    }

    // ---- 신호 읽기

    public Frame frame(int can) {
        return frames.get(can);
    }

    /** 값에 쓰는 신호 가운데 지금 들어오는 것의 수. */
    public int liveSignals() {
        int n = 0;
        for (Frame f : frames.values()) if (now - f.t <= FAST_MS) n++;
        return n;
    }

    /** 마지막으로 맞는 것을 안 때부터 지난 시간. 바뀔 때만 오는 신호는 제어기가 살아 있는 동안 늙지 않는다. */
    public long age(int can, Frame f) {
        long a = Math.max(0, now - f.t);
        Frame b = frames.get(Items.AVN);
        return b != null && Items.onChange(can) ? Math.min(a, Math.max(0, now - b.t)) : a;
    }

    /** 엔진이 도는지. 1이면 돌고 0이면 멈춤, -1이면 모름. 엔진 신호가 없어도 발전기 표시로 안다. */
    public int engine() {
        double rpm = shown("rpm");
        if (!Double.isNaN(rpm)) return rpm >= 300 ? 1 : 0;
        Frame f = frames.get(Items.AVN);
        return f == null || f.d.length < 4 || now - f.t > FAST_MS ? -1 : (f.d[1] & 128) != 0 ? 1 : 0;
    }

    public static int read(int rd, byte[] d, int at) {
        if (at < 0 || at + width(rd) > d.length) return NO_RAW;
        int b = d[at] & 255;
        switch (rd) {
            case Src.LE16: return b + (d[at + 1] & 255) * 256;
            case Src.BE16: return b * 256 + (d[at + 1] & 255);
            case Src.BE16S: return (short) (b << 8 | (d[at + 1] & 255));
            case Src.BE24: return b * 65536 + (d[at + 1] & 255) * 256 + (d[at + 2] & 255);
            case Src.LO7: return b & 127;
            case Src.LO4: return b & 15;
            case Src.LO2: return b & 3;
            case Src.HI5: return b >> 3;
            case Src.HI4: return b >> 4;
            case Src.BIT4: return (b >> 4) & 1;
            default: return b;
        }
    }

    private static int width(int rd) {
        return Src.width(rd);
    }

    private static int u(byte[] d, int i) {
        return d[i] & 255;
    }

    /** 정해진 식. 값이 없다는 표시이면 NaN. */
    private static double fixed(int fn, byte[] d) {
        if (d.length < 8) return Double.NaN;
        switch (fn) {
            case Src.F_BOOST: {
                int r = (u(d, 2) >> 4) + u(d, 3) * 16;
                return r == 0 || r == 0xfff ? Double.NaN : r;
            }
            case Src.F_AVG: {
                int r = u(d, 2) * 4 + (u(d, 3) >> 6);
                return r == 0 || r == 0x3ff ? Double.NaN : r;
            }
            case Src.F_DTE: {
                int r = u(d, 0) * 16 + (u(d, 1) >> 4);
                // 시동을 끈 뒤 계기판이 0을 보내는 꼬리값이 있어 0도 값 없음으로 본다.
                return r == 0 || r == 0xfff ? Double.NaN : r;
            }
            case Src.F_ODO_5D7: return u(d, 5) * 65536 + u(d, 6) * 256 + u(d, 7);
            // 실차에서 0.1 km 단위였다. 계기판처럼 끝자리를 버린다
            case Src.F_ODO_84ED: return (u(d, 1) * 65536 + u(d, 2) * 256 + u(d, 3)) / 10;
            case Src.F_REGEN_TEMP: {
                // OBD 22E0F1의 DPF 온도. 자리·환산·기준은 Items의 공용 상수와 같다.
                if (d.length <= Items.DPF_TEMP_AT) return Double.NaN;
                if (u(d, Items.DPF_TEMP_AT) == 255) return Double.NaN; // 0xFF는 값 없음
                double t = u(d, Items.DPF_TEMP_AT) * Items.DPF_TEMP_MUL + Items.DPF_TEMP_ADD;
                return t >= Items.DPF_REGEN_C ? 1 : 0;
            }
            default: break;
        }
        // 배터리 센서: 고장 표시가 없고 전압과 잔량이 말이 될 때만 쓴다
        double v = ((u(d, 4) & 63) * 256 + u(d, 3)) * .001 + 6;
        int soc = u(d, 2), a = u(d, 0) + u(d, 1) * 256, t = (u(d, 4) >> 6) + (u(d, 5) & 127) * 4;
        boolean settling = u(d, 6) == 255 && u(d, 7) == 255;
        if (!settling && (u(d, 6) > 127 || u(d, 7) > 127) || v < 8 || v > 16.5 || soc < 1 || soc > 100) return Double.NaN;
        switch (fn) {
            case Src.F_BV: return v;
            case Src.F_BA: return a == 0 || a == 0xffff ? Double.NaN : a * .01 - 327;
            case Src.F_BS: return soc;
            default: return t == 0 || t > 255 ? Double.NaN : t * .5 - 40;
        }
    }

    /** 처음 식으로 읽을 때만 쓰는 "값 없음" 표시들. */
    private static boolean none(Item i, Src q, Cfg c, int raw, byte[] d) {
        if (q.type == Src.OBD) {
            // TPMS는 센서가 아직 보고하지 않을 때 raw 0(0 psi / -50°C)이나 255를 준다. "연결 중"으로 다룬다.
            if (i.id.startsWith("tp") || i.id.startsWith("tt")) return raw == 0 || raw == 255;
            // 2201A0(TCM)은 엔진이 멈춰 회전수를 싣지 않을 때 d[4:6]=0000을 준다. 이 자리(RPM 대체)의 0은 값 없음으로 본다.
            if (i.id.equals("rpm") && q.can == Obd.ATF) return raw == 0;
            // 22ED27: 이 차는 b6~b8이 0xFF라 b32~b37의 16-bit 블록에서 읽는다(v3.2).
            // 전압(b34)·온도(b36)의 0xFFFF, 전류(b32, 부호)의 0xFFFF(-0.1A)는 값 없음. U8 직접 설정은 255를 지킨다.
            if (i.id.equals("bv") || i.id.equals("ba") || i.id.equals("bt")) {
                if (c.rd == Src.BE16S) return raw == -1;
                if (c.rd == Src.BE16) return raw == 0xFFFF;
                return raw == 255;
            }
            if (i.id.equals("bs") || i.id.equals("bh") || i.id.equals("bc")) return raw == 255;
            // 010B는 1바이트라 255 kPa가 상한이다. 최대 부스트에서 나오는 진짜 값이므로 버리지 않는다.
            if (i.id.equals("boost")) return raw == 0;
            // 엔진 오일 015C의 0x00/0xFF, 흡기·DPF 온도·잔량의 0xFF는 값 없음
            if (i.id.equals("oil")) return raw == 0 || raw == 255;
            if (i.id.equals("iat") || i.id.equals("dt") || i.id.equals("soot")) return raw == 255;
            // 013C 촉매 온도는 이 차에서 0x018E(≈-0.2°C)만 고정으로 온다. 배기가스 온도(110°C 이상)와 맞지 않아 값 없음으로 본다.
            if (i.id.equals("cat")) return raw == 0x018E || raw == 0xFFFF;
            return false;
        }
        if (i.id.equals("cool") || i.id.equals("boost") || i.id.equals("oil")) return raw == 0 || raw == 255;
        if (i.id.equals("regen")) return raw == 3 && c.on != 3;
        if (i.id.equals("flow") || i.id.equals("rpm")) return raw == 0xffff;
        if (i.id.startsWith("tp")) return (d[1] & 7) != 1 || (d[1] >> 3 & 3) > 2 || raw == 255;
        return q.rd == Src.U8 && raw == 255;
    }

    /** 계기판 단위가 kPa나 bar로 되어 있어도 psi로 맞춘다. */
    private static double tyreUnit(byte[] d) {
        int u = d[1] >> 3 & 3;
        return u == 1 ? .7251887 : u == 2 ? 1.4503774 : 1;
    }

    /**
     * 그 출처의 값이 유효한 시간. OBD 요청은 폴링 주기가 길면 그보다 오래 기다린다.
     * 예: 1분마다 묻는 연료 잔량은 75초까지, 30초마다 묻는 DPF는 60초까지 유지한다.
     */
    static long limit(Item i, Src q) {
        // 속도(2201A0 d[6], 3초 주기)는 OBD가 끊기면 12초 뒤 내비 CAN 속도로 대체한다(CAN 한계는 기존 FAST_MS 그대로).
        if (i.id.equals("spd") && q != null && q.type == Src.OBD) return 12000;
        if (q != null && (q.type == Src.OBD || q.type == Src.FIXED && Obd.has(q.can))) {
            Obd.Req r = Obd.get(q.can);
            if (r != null) {
                // 빠른 요청에서 나오는 느린 항목(미션오일·DPF 온도/차압 등)은 그 항목 기준 60초까지 유지한다.
                if (r.fast()) return i.fast ? FAST_MS : SLOW_MS;
                return Math.max(SLOW_MS, r.every + 15000);
            }
        }
        return i.fast ? FAST_MS : SLOW_MS;
    }

    public Val calc(Item i, Cfg c) {
        Val v = calcOne(i, c);
        Src q = i.find(c.src);
        // 처음 식으로 읽은 값이 나올 수 없는 값이면 그 출처를 믿지 않는다. 사용자가 고친 식이면 고친 결과를 그대로 보여 준다.
        boolean odd = q != null && odd(i, v.value) && c.same(Cfg.fromSrc(i, q));
        if (!Double.isNaN(v.value) && !odd) return v;
        if (q == null) return v;
        // 고른 출처가 없거나 오래됐거나 값이 무효(센티널)면 다른 출처의 처음 식으로 한 번 더 본다.
        // OBD 어댑터가 없거나 1차 요청이 거절/무응답/무효값이면 2차 출처가, OBD가 없으면 예전 CAN 값이 보이게 하려는 것이다.
        Model.Frame f = frames.get(q.can);
        boolean missing = q.type == Src.APP || q.type == Src.DIAG || f == null
            || age(q.can, f) > limit(i, q);
        if (!missing && v.ok && !odd) return v;
        for (Src s : i.src) {
            if (s == q || s.type == Src.DIAG || s.manual) continue;
            if (s.type == Src.APP && q.type == Src.APP) continue;
            Val w = calcOne(i, Cfg.fromSrc(i, s));
            if (!Double.isNaN(w.value) && !odd(i, w.value)) return w;
        }
        return v;
    }

    private Val calcOne(Item i, Cfg c) {
        Val r = new Val();
        Src q = r.src = i.find(c.src);
        if (q == null || q.type == Src.DIAG) return r;
        if (q.type == Src.APP) {
            r.value = app(q.fn);
            r.ok = !Double.isNaN(r.value);
            return r;
        }
        Frame f = frames.get(q.can);
        if (f == null) return r;
        r.age = age(q.can, f);
        if (r.age > limit(i, q)) return r;
        double x;
        if (q.type == Src.FIXED) {
            x = fixed(q.fn, f.d);
            if (Double.isNaN(x)) return r;
            r.raw = (int) Math.round(x);
            r.ok = true;
        } else if (q.type == Src.BYTE || q.type == Src.OBD) {
            int raw = read(c.rd, f.d, c.at);
            if (raw == NO_RAW || none(i, q, c, raw, f.d)) return r;
            r.raw = raw;
            r.ok = true;
            x = raw;
            if (q.type == Src.BYTE && q.can == 0x593) x *= tyreUnit(f.d);
            // 연료 잔량은 기본 자리일 때만 거른 값으로 바꾼다. 자리를 바꿨으면 읽은 값을 그대로 쓴다
            if (q.type == Src.OBD && q.can == Obd.FUEL && i.id.equals("left") && !Double.isNaN(fuelOut)
                && c.at == q.at && c.rd == q.rd) x = fuelOut;
        } else return r;
        r.in = x;
        if (i.kind == Item.SELECT) {
            r.value = r.raw == c.on ? 1 : 0;
            return r;
        }
        if (i.kind == Item.LEVER) {
            for (int k = 0; k < 4; k++) if (c.map[k] == r.raw) r.value = k;
            // 수동·스포츠 모드, 패들, 단을 고른 상태도 앞으로 가는 D다
            if (Double.isNaN(r.value)) {
                if (c.map[3] == 5 && (r.raw >= 1 && r.raw <= 4 || r.raw == 8 || r.raw == 12)) r.value = 3;
                else if (c.map[3] == 8 && (r.raw == 12 || r.raw == 16)) r.value = 3;
            }
            return r;
        }
        r.value = x * c.mul + c.add;
        if (q.factor != null) {
            double fv = shown(q.factor);
            if (Double.isNaN(fv)) {
                r.ok = false;
                r.value = Double.NaN;
                return r;
            }
            r.value *= fv;
        }
        if (q.gauge) r.value = (r.value - baro()) / 1000;
        // DPF 차압은 음수가 나올 수 없다. 영점 오프셋이 이 차와 다르면 음수는 0으로 둔다.
        if (i.id.equals("dp") && r.value < 0) r.value = 0;
        return r;
    }

    public double baro() {
        double b = shown("baro");
        return Double.isNaN(b) ? 1013 : b;
    }

    /** 나올 수 없는 값인지. */
    public static boolean odd(Item i, double v) {
        return !Double.isNaN(v) && i.kind != Item.SELECT && i.kind != Item.LEVER && (v < i.lo || v > i.hi);
    }

    /** 화면에 쓰는 값. 없거나 나올 수 없는 값이면 NaN. */
    public double shown(Item i, Cfg c) {
        double v = calc(i, c).value;
        return odd(i, v) ? Double.NaN : v;
    }

    public double shown(String id) {
        return shown(Items.ALL.get(id), cfg.get(id));
    }

    public String text(String id) {
        return Fmt.item(Items.ALL.get(id), shown(id));
    }

    /** 기어 글자. 레버 위치를 모르면 단수만 보인다. */
    public String gear() {
        double l = shown("lev"), n = shown("num");
        boolean g = !Double.isNaN(n) && n >= 1;
        if (Double.isNaN(l)) return g ? Fmt.dec(n, 0) : null;
        return l == 3 && !Double.isNaN(n) ? "D" + Fmt.dec(n, 0) : String.valueOf(Cfg.LEVERS.charAt((int) l));
    }

    /** 느린 값이 오래 그대로면 흐리게 그린다. 폴링 주기가 긴 OBD 값은 그 주기에 맞춰 흐려진다. */
    public boolean dim(String id) {
        Item i = Items.ALL.get(id);
        Cfg c = cfg.get(id);
        Val v = calc(i, c);
        Src q = v.src != null ? v.src : i.find(c.src);
        long lim = limit(i, q);
        boolean obd = q != null && (q.type == Src.OBD || q.type == Src.FIXED && Obd.has(q.can));
        long dimAt = obd ? Math.max(DIM_MS, lim - 15000) : DIM_MS;
        return !i.fast && v.age > dimAt;
    }

    // ---- 앱이 계산하는 값

    private double used() {
        if (!s.trip || Double.isNaN(shown("flow"))) return Double.NaN;
        Cfg c = cfg.get("flow");
        return Math.max(0, s.tripRaw * c.mul + s.tripH * c.add);
    }

    private double dist() {
        if (!s.trip || Double.isNaN(shown("odo")) && Double.isNaN(shown("spd"))) return Double.NaN;
        return s.tripKm + (s.tripOdo >= 0 && !Double.isNaN(shown("odo")) ? Math.min(1, s.tickKm) : s.tickKm);
    }

    /** 소모량을 받는 동안 달린 거리. 어댑터가 늦게 붙거나 끊긴 구간, 엿듣는 동안 015E가 없던 구간은 뺀다. */
    public double fuelKm() {
        double d = dist();
        return Double.isNaN(d) ? d : Math.max(0, d - s.gapKm);
    }

    private double app(int fn) {
        switch (fn) {
            case Src.A_USED: return used();
            case Src.A_DIST: return dist();
            case Src.A_ECO: {
                double u = used(), d = fuelKm();
                return u >= .005 && d >= .1 ? d / u : Double.NaN;
            }
            case Src.A_TIME: return s.trip && engineAlive() ? s.tripMs : Double.NaN;
            case Src.A_LEFT: {
                if (Double.isNaN(s.leftBase) || Double.isNaN(shown("flow"))) return Double.NaN;
                Cfg c = cfg.get("flow");
                return s.leftBase - Math.max(0, (s.lifeRaw - s.leftRaw) * c.mul + (s.lifeH - s.leftH) * c.add);
            }
            default: {
                double o = shown("odo");
                return s.regenOdo < 0 || Double.isNaN(o) ? Double.NaN : o - s.regenOdo;
            }
        }
    }

    private boolean engineAlive() {
        return !Double.isNaN(shown("rpm")) || !Double.isNaN(shown("flow")) || !Double.isNaN(shown("spd"));
    }

    /** 이번 주행 기름값(원). */
    public double cost() {
        double u = used();
        return Double.isNaN(u) ? u : u * s.price;
    }

    public void setLeft(double litres) {
        s.leftBase = litres;
        s.leftRaw = s.lifeRaw;
        s.leftH = s.lifeH;
        save = true;
    }

    /** 재생 후 달린 거리를 직접 넣는다. 누적 거리를 받은 적이 있어야 한다. */
    public void setSince(int km) {
        if (s.lastOdo < 0) return;
        s.regenOdo = Math.max(0, s.lastOdo - km);
        save = true;
    }

    /** 누적 거리 식을 고친 뒤에 부른다. 고쳐서 달라진 만큼을 달린 거리로 세지 않는다. before는 고치기 전에 보이던 값. */
    public void odoEdited(double before) {
        double o = shown("odo");
        s.tripOdo = -1;
        s.ticked = false;
        if (Double.isNaN(o)) return;
        s.lastOdo = (int) Math.round(o);
        if (Double.isNaN(before)) return;
        int d = (int) Math.round(o - before);
        if (s.regenOdo >= 0) s.regenOdo = Math.max(0, s.regenOdo + d);
        if (s.regenEnd >= 0) s.regenEnd = Math.max(0, s.regenEnd + d);
    }

    /** 내비가 다시 켜졌다. 저장된 시각은 지난번에 켰을 때의 것이라 지금 시각과 견줄 수 없다. */
    public void rebooted() {
        resetRuntime();
        s.alive = -1;
    }

    /** 정차했거나 속도를 알 수 없을 때만 고칠 수 있다. 레버나 속도 식을 잘못 고쳐도 열리지 않게 처음 식으로도 본다. */
    public boolean parked() {
        Item g = Items.ALL.get("lev"), i = Items.ALL.get("spd");
        // 레버는 바뀔 때만 오므로, 실차에서 확인한 속도가 있으면 P로 보여도 속도를 믿는다
        if (shown(i, Cfg.def(i)) > 0) return false;
        return shown("lev") == 0 && shown(g, Cfg.def(g)) == 0 || !(shown("spd") > 0);
    }

    // ---- 신호가 올 때와 0.25초마다

    /** 22C00B의 바퀴 기록(4·8·12·16번 바이트부터 4바이트)에 압력 원본이 있는지. 0과 255는 센서가 아직 보고하지 않은 자리다. */
    private static boolean tpmsRaw(byte[] d, int wheel) {
        int at = 4 + wheel * 4;
        if (d == null || d.length <= at) return false;
        int p = d[at] & 255;
        return p != 0 && p != 255;
    }

    /** 22C00B 응답에 실제 타이어 값이 하나라도 있는지. */
    public static boolean tpmsAny(byte[] d) {
        for (int w = 0; w < 4; w++) if (tpmsRaw(d, w)) return true;
        return false;
    }

    /** 정차 중 22C00B가 바퀴 자리를 0으로 보내도, 최근에 받은 바퀴별 압력·온도 4바이트를 지킨다. */
    private static byte[] mergeTpms(byte[] prev, byte[] cur) {
        if (prev == null || prev.length < 20 || cur == null || cur.length < 20) return cur;
        byte[] out = null;
        for (int w = 0; w < 4; w++) {
            int at = 4 + w * 4;
            if (!tpmsRaw(cur, w) && tpmsRaw(prev, w)) {
                if (out == null) out = cur.clone();
                System.arraycopy(prev, at, out, at, 4);
            }
        }
        return out == null ? cur : out;
    }

    public void frame(int can, byte[] data, long t) {
        if (data == null) return;
        Frame f = frames.get(can);
        if (can == Obd.TPMS_REQ && f != null && t >= f.t && t - f.t <= TPMS_KEEP_MS) data = mergeTpms(f.d, data);
        if (f == null) frames.put(can, f = new Frame());
        f.d = data;
        f.t = t;
        f.n++;
        now = Math.max(now, t);
        if (can == Obd.FUEL) fuelSample(data, t);
        Item flow = Items.ALL.get("flow"), spd = Items.ALL.get("spd"), odo = Items.ALL.get("odo");
        if (uses(flow, can) && current(flow, can)) {
            Val v = calcOne(flow, cfgFor(flow, can));
            Cfg fc = cfg.get("flow");
            boolean ok = v.ok && !odd(flow, v.value);
            addFlow(t);
            flowT = t;
            // 쓴 양은 받은 원본값을 고른 출처의 곱하기로 다시 계산하므로, 값이 같도록 원본 자리에 맞춰 넣는다.
            flowRaw = ok && fc.mul != 0 ? (v.value - fc.add) / fc.mul : Double.NaN;
            flowV = ok ? v.value : 0;
        }
        if (uses(spd, can)) {
            double v = shown("spd");
            addSpeed(t);
            spdT = t;
            spdV = v;
        }
        if (uses(odo, can)) {
            double v = shown("odo");
            if (!Double.isNaN(v)) onOdo((int) Math.round(v));
        }
    }

    /**
     * 연료 잔량 새 표본. 연료 센서는 정차 중에도 출렁여서(실차 로그: 0 km/h에서 19.5~26 L 변동)
     * 정차 시 즉시 반영하지 않는다. 최근 5표본 중앙값을 쓰되 **표본 수가 아니라 경과 시간**으로
     * 0.5 L/분 이상 움직이지 않게 한다(v3.4.9). 엿듣기에서는 22B002가 1~2Hz로 들어와 표본당
     * 0.5 L 제한이면 2초에 1.5 L씩 출렁였기 때문이다(12-30 오후 로그).
     * 시동을 껐다 켜거나 주유한 뒤처럼 5분 넘게 표본이 없었다가 오면 새 기준값으로 바로 맞춘다.
     */
    private void fuelSample(byte[] d, long t) {
        if (d == null || d.length <= 4) return;
        int raw = d[4] & 255;
        if (raw == 255) return;
        double s = raw;
        long prevAt = fuelAt;
        // 16 L 넘는 점프는 주유로 보고 바로 맞춘다. 실차 정차 출렁임은 6.5 L(13단위)까지였다
        boolean fresh = Double.isNaN(fuelOut) || fuelAt < 0 || t - fuelAt > 300000 || Math.abs(s - fuelOut) > 32;
        fuelAt = t;
        if (fresh) {
            fuelOut = s;
            java.util.Arrays.fill(fuelHist, s);
            fuelN = 1;
            return;
        }
        System.arraycopy(fuelHist, 1, fuelHist, 0, fuelHist.length - 1);
        fuelHist[fuelHist.length - 1] = s;
        if (fuelN < fuelHist.length) fuelN++;
        double[] tmp = new double[fuelN];
        System.arraycopy(fuelHist, fuelHist.length - fuelN, tmp, 0, fuelN);
        java.util.Arrays.sort(tmp);
        double med = fuelN % 2 == 1 ? tmp[fuelN / 2] : (tmp[fuelN / 2 - 1] + tmp[fuelN / 2]) / 2;
        // raw 1 = 0.5 L. 고주파(엿듣기 1~2Hz)에서는 경과 시간에 비례해 최대 0.5 L/분(=raw 1/60000ms).
        // 표본 간격이 60초 이상이면 종전처럼 표본당 0.5 L 상한을 유지한다(능동 폴링 1분 주기와 호환).
        double step = prevAt < 0 ? 1 : Math.min(1.0, Math.max(0, t - prevAt) / 60000.0);
        if (med > fuelOut + step) fuelOut += step;
        else if (med < fuelOut - step) fuelOut -= step;
        else fuelOut = med;
    }

    private static boolean readable(Src s) {
        return s.type == Src.BYTE || s.type == Src.FIXED || s.type == Src.OBD;
    }

    /** 이 신호 번호를 쓸 수 있는 출처가 하나라도 있는지. 고른 출처가 아니어도 흐름·속도·거리 계산은 한다. */
    private boolean uses(Item i, int can) {
        for (Src s : i.src) if (s.can == can && readable(s)) return true;
        return false;
    }

    /** 같은 값을 주는 출처가 둘 다 올 때, 화면에 쓰는 쪽만 쌓는다. 둘을 섞으면 확인 안 된 식의 값이 총소모량에 들어간다. */
    private boolean current(Item i, int can) {
        Val v = calc(i, cfg.get(i.id));
        return Double.isNaN(v.value) || v.src == null || v.src.can == can;
    }

    /** 받은 신호 번호에 맞는 설정. 고른 출처면 사용자가 고친 값을, 다른 출처면 그 출처의 처음 식을 쓴다. */
    private Cfg cfgFor(Item i, int can) {
        Cfg c = cfg.get(i.id);
        Src q = i.find(c.src);
        if (q != null && q.can == can) return c;
        for (Src s : i.src) if (s.can == can && readable(s)) return Cfg.fromSrc(i, s);
        return c;
    }

    /** 앞 신호의 값이 이번 신호까지 이어진 것으로 보고 더한다. */
    private void addFlow(long t) {
        long dt = t - flowT;
        if (flowT >= 0 && dt <= 0) return;
        boolean gap = flowT < 0 || dt > FAST_MS || Double.isNaN(flowRaw);
        if (gap && s.trip && !s.ended) s.gapKm += s.pendKm;
        s.pendKm = 0;
        if (gap) return;
        double h = dt / 3.6e6;
        s.lifeRaw += flowRaw * h;
        s.lifeH += h;
        if (s.trip && !s.ended) {
            s.tripRaw += flowRaw * h;
            s.tripH += h;
        }
        binL += flowV * h;
        binFlowH += h;
    }

    private void addSpeed(long t) {
        long dt = t - spdT;
        if (spdT < 0 || dt <= 0 || dt > FAST_MS || Double.isNaN(spdV)) return;
        double h = dt / 3.6e6;
        if (s.trip && !s.ended) {
            s.tickKm += spdV * h;
            s.pendKm += spdV * h;
        }
        binKm += spdV * h;
        binSpdH += h;
    }

    private void onOdo(int o) {
        if (o != s.lastOdo) {
            s.lastOdo = o;
            save = true;
        }
        if (!s.trip || s.ended) return;
        if (s.tripOdo < 0 || o < s.tripOdo) {
            s.tripKm += s.tickKm;
            s.tickKm = 0;
            s.tripOdo = o;
            return;
        }
        int d = o - s.tripOdo;
        if (d == 0) return;
        // 첫 눈금까지는 속도로 잰 거리를 쓰고, 그다음부터는 계기판 눈금을 그대로 더한다
        s.tripKm += s.ticked ? d : Math.max(d - 1, Math.min(d, s.tickKm));
        s.ticked = true;
        s.tickKm = 0;
        s.tripOdo = o;
    }

    private void startTrip(long t) {
        s.trip = true;
        s.ended = false;
        s.offMs = s.tripMs = s.tripRaw = s.tripH = s.tripKm = s.tickKm = s.gapKm = s.pendKm = 0;
        s.ticked = false;
        double o = shown("odo");
        s.tripOdo = Double.isNaN(o) ? -1 : (int) Math.round(o);
        // 시동을 꺼서 멈춘 재생은 끝난 것으로 세지 않는다. 끄기 전에 이미 끝난 것은 센다
        if (s.regenOn) closeRegen(t, s.regenEnd >= 0);
        s.regenMs = 0;
        regenSeen = regenLast = -1;
        event(t, "trip start odo " + s.tripOdo);
        save = true;
    }

    public void tick(long t) {
        now = Math.max(now, t);
        long gap = lastTick < 0 ? 0 : t - lastTick;
        double dt = gap > 0 && gap <= 2000 ? gap : 0;
        lastTick = t;
        int e = engine();
        boolean alive = engineAlive(), run = e < 0 ? shown("flow") > .05 || shown("spd") > 0 : e == 1;
        if (alive) {
            long hole = t - s.alive;
            if (!s.trip || s.alive < 0 || hole < 0 || hole > NEW_TRIP_MS) s.ended = true;
            if (run) {
                s.offMs = 0;
                if (s.ended) startTrip(t);
            } else {
                s.offMs += dt;
                // 1분 넘게 엔진이 꺼져 있었으면 재출발 뒤 연료 표본을 새 기준으로 받는다(단기 주유 대응)
                if (s.offMs > 60000) {
                    fuelN = 0;
                    fuelOut = Double.NaN;
                    fuelAt = -1;
                }
                if (s.offMs > OFF_MS) s.ended = true;
            }
            s.alive = t;
            if (s.trip && !s.ended) s.tripMs += dt;
        }
        regen(t, dt, run);
        bins(t);
        if (wasAlive && !alive) {
            event(t, "signal lost");
            save = true;
        } else if (!wasAlive && alive) event(t, "signal");
        wasAlive = alive;
        if (lastSave < 0) lastSave = t;
        if (alive && t - lastSave >= SAVE_MS) save = true;
        if (save) lastSave = t;
    }

    /** 재생 판정에 쓰는 DPF 온도 값. 그 출처 프레임이 2.5초 넘게 오래됐으면 값 없음으로 본다. */
    private double regenValue() {
        Item i = Items.ALL.get("regen");
        Src q = i.find(cfg.get("regen").src);
        if (q == null) return Double.NaN;
        Frame f = frames.get(q.can);
        if (f == null || age(q.can, f) > FAST_MS) return Double.NaN;
        return shown("regen");
    }

    private void regen(long t, double dt, boolean run) {
        double g = regenValue();
        if (Double.isNaN(g)) {
            regenSeen = -1;
            return;
        }
        if (g > .5) {
            if (regenSeen < 0) regenSeen = t;
            regenLast = t;
            regenOff = 0;
            if (s.regenEnd >= 0) {
                s.regenEnd = -1;
                save = true;
            }
            if (!s.regenOn && run && t - regenSeen >= 1000) {
                s.regenOn = true;
                s.regenMs = 0;
                s.regenFrom = shown("soot");
                if (!Double.isNaN(s.regenFrom)) s.startG = s.regenFrom;
                event(t, "regen start soot " + s.regenFrom + " odo " + s.lastOdo);
                save = true;
            }
            if (s.regenOn && run) s.regenMs += dt;
            return;
        }
        regenSeen = -1;
        if (!s.regenOn) return;
        // 시동이 꺼지거나 신호가 끊긴 사이에 없어진 표시는 재생이 끝난 것인지 알 수 없다
        if (regenOff < REGEN_SURE_MS && (!run || regenLast < 0 || t - regenLast > regenOff + REGEN_SURE_MS)) {
            closeRegen(t, s.regenEnd >= 0);
            return;
        }
        if (regenOff == 0) regenOffOdo = Double.isNaN(shown("odo")) ? -1 : s.lastOdo;
        if (run) regenOff += Math.max(1, dt);
        if (regenOff < REGEN_SURE_MS) return;
        if (s.regenEnd < 0) {
            double soot = shown("soot");
            // 잔량을 확인한 뒤에는 실제로 줄었는지도 본다
            boolean fell = !cfg.get("soot").ok || Double.isNaN(soot) || Double.isNaN(s.regenFrom) || soot < s.regenFrom;
            if (s.regenMs >= REGEN_MIN_MS && fell && regenOffOdo >= 0) {
                s.regenEnd = regenOffOdo;
                save = true;
            }
        }
        if (regenOff >= REGEN_END_MS) closeRegen(t, s.regenEnd >= 0);
    }

    private void closeRegen(long t, boolean done) {
        event(t, "regen " + (done ? "end" : "stopped") + " soot " + shown("soot") + " odo " + (done ? s.regenEnd : s.lastOdo) + " min " + Fmt.dec(s.regenMs / 60000, 1));
        if (done) s.regenOdo = s.regenEnd;
        s.regenOn = false;
        s.regenEnd = -1;
        regenOff = 0;
        save = true;
    }

    private void bins(long t) {
        if (binAt < 0 || t < binAt || t - binAt > BIN_MS * BINS) {
            java.util.Arrays.fill(bins, Float.NaN);
            java.util.Arrays.fill(binRegen, false);
            clearBin(t);
            return;
        }
        if (shown("regen") > .5) binRg = true;
        while (t - binAt >= BIN_MS) {
            System.arraycopy(bins, 1, bins, 0, BINS - 1);
            System.arraycopy(binRegen, 1, binRegen, 0, BINS - 1);
            double v = Double.NaN;
            if (binSpdH > 0 && binFlowH > 0) {
                double kmh = binKm / binSpdH, lh = binL / binFlowH;
                v = kmh < 1 ? 0 : lh < .05 ? ECO_TOP : Math.min(ECO_TOP, kmh / lh);
            }
            bins[BINS - 1] = (float) v;
            binRegen[BINS - 1] = binRg;
            clearBin(binAt + BIN_MS);
        }
    }

    private void clearBin(long at) {
        binAt = at;
        binKm = binL = binSpdH = binFlowH = 0;
        binRg = false;
    }

    private void event(long t, String e) {
        events.append(t).append(",,").append(e).append('\n');
    }
}
