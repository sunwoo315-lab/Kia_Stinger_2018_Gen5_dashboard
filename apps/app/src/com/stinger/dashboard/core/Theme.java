package com.stinger.dashboard.core;

/**
 * 화면 테마(페이지 구성). Android를 쓰지 않는다.
 * - ANALYZE: 기존 5페이지(주행·DPF·에코·타이어·배터리·신호 확인)
 * - F1:      게이지(1번) · 최근 3분 속도/RPM 추이 그래프(2번) · 다이노 그래프(3번) + 설정.
 *            하단 탭바 없이 화면을 꽉 채우고, 맨 위 왼쪽 F1 표시를 누르면 다음 페이지로 돈다(1→2→3→1).
 *            구석의 설정 버튼으로 신호 확인 화면을 연다.
 * - CLOCK:   시계·주행·DPF·설정 4페이지(설정에서 테마를 바꿔 다른 테마로 나간다)
 */
public final class Theme {
    public static final String ANALYZE = "analyze", F1 = "f1", CLOCK = "clock";
    public static final String[] KEYS = {ANALYZE, F1, CLOCK};
    public static final String[] NAMES = {"분석 테마", "F1 테마", "시계 테마"};

    /** 페이지 종류. 테마마다 번호가 다른 페이지가 배치된다. */
    public static final int PAGE_DRIVE = 0, PAGE_DPF = 1, PAGE_ECO = 2, PAGE_TYRE = 3, PAGE_SIG = 4, PAGE_F1_DRIVE = 5, PAGE_F1_TRACE = 6, PAGE_CLOCK = 7, PAGE_F1_DYNO = 8;
    public static final int[] PAGE_NAMES = {PAGE_DRIVE, PAGE_DPF, PAGE_ECO, PAGE_TYRE, PAGE_SIG, PAGE_F1_DRIVE, PAGE_F1_TRACE, PAGE_CLOCK, PAGE_F1_DYNO};

    private static final int[][] PAGES = {
        {PAGE_DRIVE, PAGE_DPF, PAGE_ECO, PAGE_TYRE, PAGE_SIG},
        {PAGE_F1_DRIVE, PAGE_F1_TRACE, PAGE_F1_DYNO, PAGE_SIG},
        {PAGE_CLOCK, PAGE_DRIVE, PAGE_DPF, PAGE_SIG}
    };
    private static final String[][] TABS = {
        {"주행", "DPF", "에코", "타이어·배터리", "신호 확인"},
        {"게이지", "추이", "다이노", "설정"},
        {"시계", "주행", "DPF", "설정"}
    };

    private Theme() {}

    /** 모르는 키는 분석 테마로 본다. */
    public static int index(String key) {
        if (key != null) for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
        return 0;
    }

    public static String name(String key) { return NAMES[index(key)]; }

    public static int[] pages(String key) { return PAGES[index(key)].clone(); }

    public static String[] tabs(String key) { return TABS[index(key)].clone(); }

    public static int indexOf(String key, int page) {
        int[] p = PAGES[index(key)];
        for (int i = 0; i < p.length; i++) if (p[i] == page) return i;
        return -1;
    }

    public static int first(String key) { return PAGES[index(key)][0]; }

    /** 자동 화면 순환에 이 테마의 페이지가 쓰이는지. F1은 게이지·추이·다이노 3페이지를 돈다. */
    public static boolean cycles(String key, int page) {
        if (key.equals(F1)) return page == PAGE_F1_DRIVE || page == PAGE_F1_TRACE || page == PAGE_F1_DYNO;
        if (key.equals(CLOCK)) return page == PAGE_DRIVE || page == PAGE_DPF;
        return page == PAGE_DRIVE || page == PAGE_DPF || page == PAGE_ECO || page == PAGE_TYRE;
    }

    /** 자동 화면 순환의 다음 페이지(테마별). F1은 게이지 → 추이 → 다이노 → 게이지. */
    public static int nextAuto(String key, int page) {
        if (key.equals(F1)) return page == PAGE_F1_DRIVE ? PAGE_F1_TRACE : page == PAGE_F1_TRACE ? PAGE_F1_DYNO : PAGE_F1_DRIVE;
        if (key.equals(CLOCK)) return page == PAGE_DRIVE ? PAGE_DPF : PAGE_DRIVE;
        if (page == PAGE_DRIVE) return PAGE_DPF;
        if (page == PAGE_DPF) return PAGE_ECO;
        if (page == PAGE_ECO) return PAGE_TYRE;
        return PAGE_DRIVE;
    }

    /** 자동 순환 시작 페이지. */
    public static int autoFirst(String key) { return key.equals(F1) ? PAGE_F1_DRIVE : PAGES[index(key)][0]; }
}
