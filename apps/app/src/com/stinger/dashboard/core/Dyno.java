package com.stinger.dashboard.core;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * F1 다이노(RPM×부하) 집계. 2.2 디젤 제원에 맞춰 RPM 950~4000은 100 rpm 31칸(중심 1000~4000),
 * 4000 초과~5500은 250 rpm 6칸(위 끝 4250·4500·4750·5000·5250·5500: 4350은 4500 칸)으로 나누고,
 * 엔진 부하 0~100%를 4칸(L1 0~50 미만, L2 50~80 미만, L3 80~90 미만, L4 90~100)으로 나눈
 * 37×4=148셀에 적중 횟수·토크/마력 평균·최대를 누적한다.
 * 월별 CSV(dyno_YYYY-MM.csv) 한 줄이 셀 하나와 같다. 예전 3부하 밴드(108줄·111줄) CSV의 L3(80~100)는
 * 새 L4(90~100)로 합쳐 읽고, 4000 초과 고RPM 밴드도 250 rpm 새 칸으로 합친다.
 * Android에 기대지 않아 PC에서 시험한다.
 */
public final class Dyno {
    public static final int RPM_BANDS = 37, LOAD_BANDS = 4, CELLS = RPM_BANDS * LOAD_BANDS;
    public static final int RPM_FIRST = 1000, RPM_STEP = 100, RPM_LAST = 4000;
    /** 4000 초과 고RPM 칸: 위 끝 4250부터 250 간격, 5500이 마지막. */
    public static final int HIGH_FIRST = 4250, HIGH_STEP = 250, HIGH_LAST = 5500;
    public static final int BASE_BANDS = (RPM_LAST - RPM_FIRST) / RPM_STEP + 1;
    public static final int RPM_MIN = 950, RPM_MAX_INCL = HIGH_LAST;
    /** 그래프에 그리는 최소 적중: 저·중부하(L1/L2)는 3회, 고부하(L3·L4, 부하 80% 이상)는 1회. */
    public static final int MIN_HITS = 3, MIN_HITS_WOT = 1;
    /** 변속 직후 이 시간 안의 프레임은 적중에서 뺀다(저·중부하에만 적용). */
    public static final long SHIFT_HOLD_MS = 500;
    /** 직전 프레임 대비 엔진 부하 변화가 이만큼(%%p) 이상이면 과도기로 본다. */
    public static final double LOAD_JUMP = 40.0;
    /** 마지막으로 적중한 셀을 '실시간'으로 반짝 표시하는 시간. */
    public static final long LIVE_HOLD_MS = 6000;
    /** 과도기 필터 스위치(상수로 분리). */
    public static boolean FILTER_SHIFT = true, FILTER_LOAD_JUMP = true;
    public static final String HEADER = "month,rpm_band,load_band,hit_count,torque_avg,torque_max,hp_avg,hp_max";
    static final String[] LOAD_NAMES = {"L1", "L2", "L3", "L4"};

    private final long[] hits = new long[CELLS];
    private final double[] tqSum = new double[CELLS], hpSum = new double[CELLS];
    private final float[] tqMax = new float[CELLS], hpMax = new float[CELLS];
    private String lastGear;
    private double lastLoad = Double.NaN;
    private long ignoreUntil = Long.MIN_VALUE;
    private int lastRi = -1, lastLb = -1;
    private long lastAt;

    public void clear() {
        for (int i = 0; i < CELLS; i++) {
            hits[i] = 0;
            tqSum[i] = 0; hpSum[i] = 0;
            tqMax[i] = 0; hpMax[i] = 0;
        }
        lastGear = null;
        lastLoad = Double.NaN;
        ignoreUntil = Long.MIN_VALUE;
        lastRi = -1; lastLb = -1; lastAt = 0;
    }

    /**
     * RPM 밴드: 4000 이하는 100 rpm 중심으로 반올림(1950~2049 → 2000, 4000까지),
     * 4000 초과는 250 rpm 위 끝으로 올림(4001~4250 → 4250, 4250~4500 → 4500, 즉 4350 → 4500).
     * 범위(950~5500) 밖은 -1.
     */
    public static int rpmBand(double rpm) {
        if (Double.isNaN(rpm) || rpm < RPM_MIN || rpm > RPM_MAX_INCL) return -1;
        if (rpm <= RPM_LAST) {
            int band = ((int) (rpm + 50) / RPM_STEP) * RPM_STEP;
            return band < RPM_FIRST || band > RPM_LAST ? -1 : band;
        }
        int band = (int) Math.ceil(rpm / (double) HIGH_STEP) * HIGH_STEP;
        return band > HIGH_LAST ? -1 : band;
    }

    /** 엔진 부하 밴드: L1 0~50 미만, L2 50~80 미만, L3 80~90 미만, L4 90~100(포함). 범위 밖은 -1. */
    public static int loadBand(double load) {
        if (Double.isNaN(load) || load < 0 || load > 100) return -1;
        return load < 50 ? 0 : load < 80 ? 1 : load < 90 ? 2 : 3;
    }

    /** 고부하 대역(부하 80% 이상, L3·L4): 1회부터 보이고 변속·급변 과도기 필터를 면제한다. */
    public static boolean highLoad(int lb) {
        return lb >= LOAD_BANDS - 2;
    }

    public static String loadBandName(int lb) {
        return lb >= 0 && lb < LOAD_BANDS ? LOAD_NAMES[lb] : "";
    }

    public static int parseLoadBand(String s) {
        if (s == null) return -1;
        s = s.trim();
        for (int i = 0; i < LOAD_NAMES.length; i++) if (LOAD_NAMES[i].equalsIgnoreCase(s) || String.valueOf(i + 1).equals(s)) return i;
        return -1;
    }

    public static int rpmIndex(int rpmBand) {
        if (rpmBand >= RPM_FIRST && rpmBand <= RPM_LAST && (rpmBand - RPM_FIRST) % RPM_STEP == 0)
            return (rpmBand - RPM_FIRST) / RPM_STEP;
        if (rpmBand >= HIGH_FIRST && rpmBand <= HIGH_LAST && (rpmBand - HIGH_FIRST) % HIGH_STEP == 0)
            return BASE_BANDS + (rpmBand - HIGH_FIRST) / HIGH_STEP;
        return -1;
    }

    /** 칸 인덱스의 RPM 표시값(밴드): 0..30 → 1000..4000(100 간격), 31..36 → 4250..5500(250 간격). */
    public static int rpmAt(int ri) {
        if (ri < 0 || ri >= RPM_BANDS) return -1;
        if (ri < BASE_BANDS) return RPM_FIRST + ri * RPM_STEP;
        return HIGH_FIRST + (ri - BASE_BANDS) * HIGH_STEP;
    }

    public static String monthKey(long epochMs) {
        return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date(epochMs));
    }

    public static String fileName(String month) {
        return "dyno_" + month + ".csv";
    }

    /**
     * 실시간 OBD2 값 하나를 버킷에 넣는다. 유효하면 true.
     * 토크/마력이 0 이하이거나 범위 밖이면 버리고, 변속 직후 500ms 안이거나 부하가 급변한
     * 첫 프레임은 과도기로 보고 건너뛴다(그 값은 다음 프레임 비교 기준으로 남긴다).
     */
    public boolean add(double rpm, double load, double torque, double hp, long now, String gear) {
        if (Double.isNaN(rpm) || Double.isNaN(load) || Double.isNaN(torque) || Double.isNaN(hp)) return false;
        if (Double.isInfinite(rpm) || Double.isInfinite(load) || Double.isInfinite(torque) || Double.isInfinite(hp)) return false;
        int rb = rpmBand(rpm), lb = loadBand(load);
        if (rb < 0 || lb < 0 || torque <= 0 || hp <= 0) return false;
        // 기어 변경 감지: 바뀐 뒤 SHIFT_HOLD_MS 동안은 적중에서 뺀다.
        if (gear != null && gear.length() > 0) {
            if (lastGear != null && !lastGear.equals(gear)) ignoreUntil = now + SHIFT_HOLD_MS;
            lastGear = gear;
        }
        double prevLoad = lastLoad;
        lastLoad = load;
        // 고부하(L3·L4, 부하 80% 이상) 프레임은 변속·팁인 순간에도 실제 가속 표본이라 필터를 걸지 않는다.
        boolean wot = highLoad(lb);
        if (!wot && FILTER_SHIFT && now < ignoreUntil) return false;
        if (!wot && FILTER_LOAD_JUMP && !Double.isNaN(prevLoad) && Math.abs(load - prevLoad) >= LOAD_JUMP) return false;
        int idx = rpmIndex(rb) * LOAD_BANDS + lb;
        hits[idx]++;
        tqSum[idx] += torque; hpSum[idx] += hp;
        if (torque > tqMax[idx]) tqMax[idx] = (float) torque;
        if (hp > hpMax[idx]) hpMax[idx] = (float) hp;
        lastRi = rpmIndex(rb); lastLb = lb; lastAt = now;
        return true;
    }

    public int cells() { return CELLS; }
    /** 그래프에 그릴지: 저·중부하(L1/L2)는 3회 이상, 고부하(L3·L4)는 1회부터. */
    public boolean visible(int ri, int lb) { return hits[ri * LOAD_BANDS + lb] >= (highLoad(lb) ? MIN_HITS_WOT : MIN_HITS); }
    /** 마지막으로 적중한 셀의 rpm 밴드 인덱스(-1이면 없음) · 부하 밴드 · 시각. */
    public int lastRpmIndex() { return lastRi; }
    public int lastLoadBand() { return lastLb; }
    public long lastAt() { return lastAt; }
    public long hits(int ri, int lb) { return hits[ri * LOAD_BANDS + lb]; }
    public double torqueAvg(int ri, int lb) { long h = hits[ri * LOAD_BANDS + lb]; return h == 0 ? 0 : tqSum[ri * LOAD_BANDS + lb] / h; }
    public double torqueMax(int ri, int lb) { return tqMax[ri * LOAD_BANDS + lb]; }
    public double hpAvg(int ri, int lb) { long h = hits[ri * LOAD_BANDS + lb]; return h == 0 ? 0 : hpSum[ri * LOAD_BANDS + lb] / h; }
    public double hpMax(int ri, int lb) { return hpMax[ri * LOAD_BANDS + lb]; }
    public long totalHits() { long s = 0; for (long h : hits) s += h; return s; }

    static String f1(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "0.0";
        return String.format(Locale.US, "%.1f", v);
    }

    /** 월별 CSV 전체. 148셀을 RPM 오름차순·L1..L4 순서로 모두 쓴다(적중 0이면 평균·최대 0.0). */
    public String toCsv(String month) {
        StringBuilder b = new StringBuilder(8192);
        b.append(HEADER).append("\r\n");
        for (int ri = 0; ri < RPM_BANDS; ri++) {
            int rpm = rpmAt(ri);
            for (int lb = 0; lb < LOAD_BANDS; lb++) {
                int idx = ri * LOAD_BANDS + lb;
                long h = hits[idx];
                b.append(month).append(',').append(rpm).append(',').append(LOAD_NAMES[lb]).append(',').append(h).append(',')
                    .append(f1(h > 0 ? tqSum[idx] / h : 0)).append(',').append(f1(tqMax[idx])).append(',')
                    .append(f1(h > 0 ? hpSum[idx] / h : 0)).append(',').append(f1(hpMax[idx])).append("\r\n");
            }
        }
        return b.toString();
    }

    /** 월별 CSV를 읽어 버킷을 채운다. 읽은 유효 줄 수를 돌려준다.
     *  예전 3부하 밴드(L1~L3) CSV는 L4 줄이 없으므로, 그 L3(80~100)는 새 L4(90~100)로 합쳐 읽는다. */
    public int loadCsv(String text) {
        clear();
        if (text == null) return 0;
        boolean old3 = !text.contains(",L4,");
        int ok = 0, lineNo = 0;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (lineNo++ == 0) {
                if (line.startsWith("\uFEFF")) line = line.substring(1);
                if (line.equals(HEADER)) continue;
                if (line.startsWith("month,")) continue;
            }
            String[] a = line.split(",", -1);
            if (a.length != 8) continue;
            try {
                int rpm = Integer.parseInt(a[1].trim());
                int lb = parseLoadBand(a[2]);
                if (old3 && lb == 2) lb = 3; // 예전 L3(80~100) → 새 L4(90~100)
                int ri = rpmIndex(rpm);
                // 예전 100 rpm CSV의 4100~4400 밴드는 250 rpm 고RPM 밴드(4250·4500…)로 합친다.
                if (ri < 0 && rpm > RPM_LAST && rpm <= HIGH_LAST)
                    ri = rpmIndex((int) Math.ceil(rpm / (double) HIGH_STEP) * HIGH_STEP);
                if (ri < 0 || lb < 0) continue;
                long h = Long.parseLong(a[3].trim());
                double ta = Double.parseDouble(a[4].trim());
                double tm = Double.parseDouble(a[5].trim());
                double pa = Double.parseDouble(a[6].trim());
                double pm = Double.parseDouble(a[7].trim());
                if (h < 0) continue;
                int idx = ri * LOAD_BANDS + lb;
                if (h == 0) { ok++; continue; }
                // 같은 새 칸으로 합쳐지는 예전 줄이 있으면 적중·합계는 더하고 최대는 최댓값.
                hits[idx] += h;
                tqSum[idx] += ta * h;
                if (tm > tqMax[idx]) tqMax[idx] = (float) tm;
                hpSum[idx] += pa * h;
                if (pm > hpMax[idx]) hpMax[idx] = (float) pm;
                ok++;
            } catch (NumberFormatException e) {
                // 잘못된 줄은 건너뛴다
            }
        }
        return ok;
    }
}
