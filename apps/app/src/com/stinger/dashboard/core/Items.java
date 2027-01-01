package com.stinger.dashboard.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 값 53개의 목록과 처음 식.
 * 식의 출처: i30-pd-dashboard의 신호 환산식(MIT), 내비 펌웨어의 com.lge.ivi.message 클래스, opendbc,
 * 그리고 스팅어 2.2 디젤에서 Torque Pro로 확인한 Stinger2018_D22_TorquePIDs.csv.
 * 내비 메시지 0x84xx·0x86xx는 실차에서 확인했으므로 앞(기본)에 둔다.
 * 0x88xx를 거쳐 오는 CAN 신호(0x316·0x329·0x492…)는 이 차에서 한 번도 온 적이 없고 환산식도 확인하지 못해,
 * v3.0부터 OBD 뒤의 대체 출처로 둔다. 실차에서 OBD 값과 비교해 맞은 항목만 앞으로 옮긴다.
 */
public final class Items {
    /** 내비 제어기가 0.5초마다 보내는 상태(PERIODIC_AVN_STATUS): b1의 맨 위 비트가 발전기(엔진), b3이 km/h 속도. */
    public static final int AVN = 0x8610;

    /** LG 메시지 번호 → 차량 신호 번호. 0x5D7을 뺀 0x84xx와 0x86xx는 신호 번호를 몰라 메시지 번호를 그대로 쓴다. */
    public static final int[][] LG = {
        {0x8861, 0x316}, {0x8862, 0x329}, {0x8863, 0x545}, {0x8864, 0x547}, {0x8866, 0x492}, {0x8867, 0x200}, {0x8874, 0x111}, {0x8875, 0x112},
        {0x885C, 0x593}, {0x8860, 0x549}, {0x84D6, 0x5D7}, {0x84D5, 0x84D5}, {0x84D7, 0x84D7}, {0x84ED, 0x84ED},
        {0x84FA, 0x84FA}, {AVN, AVN}, {0x8611, 0x8611}};

    /**
     * 이 차의 내비가 원래 보내지 않는 신호. 앞의 6개는 제어기(MICOM) 게이트가 닫혀 있고,
     * 뒤의 4개는 게이트 목록에도 없는데 실차 로그에서 한 번도 오지 않았다. 고장으로 세지 않는다.
     */
    static final int[] ABSENT = {0x316, 0x329, 0x492, 0x200, 0x111, 0x112, 0x545, 0x547, 0x549, 0x593};

    public static boolean absent(int can) {
        for (int c : ABSENT) if (c == can) return true;
        return false;
    }

    /** 값이 바뀔 때만 오는 신호. 제어기가 살아 있으면 마지막 값이 지금 값이다. */
    public static boolean onChange(int can) {
        return can == 0x5D7 || can == 0x84D5 || can == 0x84D7 || can == 0x84ED || can == 0x84FA;
    }

    /** 화면에는 쓰지 않고 기록만 하는 메시지. 엔진 신호가 안 올 때 다른 신호는 오는지 비교하는 데 쓴다. */
    public static final int[] LISTEN_ONLY = {
        0x8850, 0x8851, 0x8852, 0x8853, 0x8854, 0x8855, 0x8856, 0x8857, 0x8858, 0x885A, 0x885D, 0x885E, 0x885F, 0x8865, 0x886D, 0x886E, 0x886F,
        0x8876, 0x8877, 0x8878, 0x8879, 0x887B, 0x887C};

    /** 22E0F1 DPF 온도 자리·환산·재생 기준. dt 항목과 Model.fixed(F_REGEN_TEMP)가 함께 쓴다. */
    static final int DPF_TEMP_AT = 32;
    static final double DPF_TEMP_MUL = 4.70588, DPF_TEMP_ADD = 99, DPF_REGEN_C = 550;

    public static final String[] GROUPS = {"주행", "연료", "DPF", "타이어", "배터리·기타", "엔진"};
    public static final Item[][] BY_GROUP;
    public static final Map<String, Item> ALL = new LinkedHashMap<String, Item>();
    public static final double TANK = 60;

    private static Item num(String id, String n, String u, int dec, double lo, double hi, boolean fast, Src... s) {
        return new Item(id, n, u, dec, lo, hi, fast, Item.NUM, s);
    }

    static {
        Obd.Req rpm = Obd.get(Obd.RPM), cool = Obd.get(Obd.COOL), map = Obd.get(Obd.MAP), maf = Obd.get(Obd.MAF),
            flow = Obd.get(Obd.FLOW), volt = Obd.get(Obd.VOLT),
            atf = Obd.get(Obd.ATF), soot = Obd.get(Obd.SOOT), dpf = Obd.get(Obd.DPF),
            since = Obd.get(Obd.SINCE), bat = Obd.get(Obd.BAT), tpms = Obd.get(Obd.TPMS_REQ), fuel = Obd.get(Obd.FUEL),
            baro = Obd.get(Obd.BARO), baroStd = Obd.get(Obd.BARO_STD), sulfur = Obd.get(Obd.SULFUR),
            crank = Obd.get(Obd.CRANK),
            load = Obd.get(Obd.LOAD), thr = Obd.get(Obd.THR), pedal = Obd.get(Obd.PEDAL),
            rail = Obd.get(Obd.RAIL), inj = Obd.get(Obd.INJ), tq = Obd.get(Obd.TQ), egt = Obd.get(Obd.EGT),
            cat = Obd.get(Obd.CAT);
        String[] w = {"앞 왼쪽", "앞 오른쪽", "뒤 왼쪽", "뒤 오른쪽"};
        Item[] tyre = new Item[8];
        // 22C00B 답은 바퀴마다 [압력(×0.2 psi), 온도(raw−50°C), 상태, 0] 4바이트이고 순서는 앞왼쪽·앞오른쪽·뒤오른쪽·뒤왼쪽이다.
        // OBDb Kia-Stinger 2018~2023 실차 캡처(예: A6 53 04 00 → 33.2psi/33°C)와 Kia 포럼의 바이트 설명이 일치한다.
        // 그래서 뒤 두 바퀴가 바뀌지 않게 16(뒤왼쪽)·12(뒤오른쪽) 순으로 읽는다. 꼬리의 AB 96 반복은 바퀴 값이 아니다.
        for (int i = 0; i < 4; i++) {
            int[] pi = {4, 8, 16, 12}, ti = {5, 9, 17, 13};
            tyre[i] = num("tp" + i, w[i] + " 공기압", "psi", 0, 0, 60, false,
                Src.obd(tpms, pi[i], Src.U8, .2, 0), Src.at(0x593, 2 + i, Src.U8, 1, 0));
            tyre[4 + i] = num("tt" + i, w[i] + " 온도", "°C", 0, -50, 120, false,
                Src.obd(tpms, ti[i], Src.U8, 1, -50));
        }
        BY_GROUP = new Item[][] {
            {
                num("rpm", "회전수", "rpm", 0, 0, 7000, true,
                    Src.obd(rpm, 0, Src.BE16, .25, 0),
                    // 2201A0(TCM 7E1→7E9) d[4:6] BE ÷4. 엿듣기 중 010C가 없을 때 사용한다(OBDb STINGER_RPM_7E1).
                    Src.obd(atf, 4, Src.BE16, .25, 0),
                    Src.at(0x316, 2, Src.LE16, .25, 0)),
                // 속도: 2201A0(TCM) d[6] 차속 km/h [OBDb]. 3초 주기라 느리지만 1 km/h 단위로 0x8610 d[3](3 km/h 단위)보다 출렁임이 적다. 없으면 내비 CAN으로 대체.
                num("spd", "속도", "km/h", 0, 0, 260, true, Src.obd(atf, 6, Src.U8, 1, 0), Src.at(AVN, 3, Src.U8, 1, 0), Src.at(0x8611, 1, Src.U8, 1, 0)),
                num("num", "기어 단수", "단", 0, 0, 8, true, Src.obd(atf, 21, Src.U8, 1, 0), Src.at(0x112, 1, Src.LO4, 1, 0)),
                new Item("lev", "변속 레버", "", 0, 0, 3, true, Item.LEVER,
                    Src.at(0x84D7, 0, Src.LO4, 1, 0),
                    Src.obd(atf, 20, Src.U8, 1, 0).map(11, 10, 9, 8),
                    Src.at(0x111, 1, Src.LO4, 1, 0)),
                // 냉각수 대체(v3.4.4): 22ED01 d[11]·22E0F1 d[8] ×0.784314 − 50 °C. 12-29·30 652쌍 0105 대비 평균 오차 1.42°C(최대 4.59), 08:48 raw 114→115→116 = 39.41→40.20→40.98°C.
                // v3.4.5: 22ED94 d[4]+63이 22ED01 d[11]과 같은 값(97%, 62~64) → d4×0.784314−0.5882 [추정].
                num("cool", "냉각수", "°C", 0, -40, 150, false,
                    Src.obd(cool, 0, Src.U8, 1, -40),
                    Src.obd(baro, 11, Src.U8, .784314, -50),   // 22ED01 d[11]
                    Src.obd(dpf, 8, Src.U8, .784314, -50),     // 22E0F1 d[8]
                    Src.obd(soot, 4, Src.U8, .784314, -0.5882, "OBD 22ED94 d[4]+63이 22ED01 d[11]과 같은 값임을 확인(97%)해 냉각수로 환산 [추정]"),
                    Src.at(0x329, 1, Src.U8, .75, -48)),
                num("atf", "미션오일", "°C", 0, -40, 170, false, Src.obd(atf, 13, Src.U8, 1, -40), Src.at(0x111, 4, Src.U8, 1, -40)),
                num("boost", "부스트", "bar", 2, -1.1, 3, true,
                    Src.obdGauge(map, 0, Src.U8, 10, 0, "OBD 010B 흡기 매니폴드 절대압(kPa×10=hPa)에서 대기압을 빼고 bar로 바꿉니다."),
                    // 22ED01 d[25] ×13.72549 hPa(절대압) − 대기압(22ED01 d9). OBDb K5 BOOST_P·12-30 로그 0.03~0.14 bar 일치.
                    Src.obdGauge(baro, 25, Src.U8, 13.72549, 0, "OBD 22ED01 d[25] 절대압(×13.72549 hPa)에서 대기압을 빼고 bar로 바꿉니다."),
                    // 펌웨어(TmuEventPCanDataEMS19.parse)에서 CrEmsBstPre의 자리(데이터 2번의 위 4비트, 3번)는 확인했다. 곱하기 1.322는 미검증이다.
                    Src.fixed(0x492, Src.F_BOOST, 1.322, 0, "0x492b", "0x492 LG식", true, "b2의 위 4비트와 b3을 이어서 읽습니다. 환산식은 실차에서 확인하지 않았습니다.")),
                new Item("lock", "락업 클러치", "", 0, 0, 1, true, Item.SELECT,
                    Src.obd(atf, 22, Src.BIT4, 1, 0), Src.at(0x111, 7, Src.LO2, 1, 0)).labels("OFF", "ON", "ON인 값"),
                // 22ED05 ECM d[30] ×600/255 Nm. 스팅어 OBDb 정의에는 없고, i30·K5·Sportage 등 현대/기아 OBDb의
                // Crankshaft torque 정의와 실차 22ED05 d[30] 변동(7→16.5, 54→127 Nm)·d[31] 상관(r≈0.97)을 근거로 한 [추정] 값이다.
                // 신호 확인 '엔진' 그룹은 10칸이 꽉 차서(2열×5줄) '주행' 그룹 끝에 둔다.
                num("ctq", "크랭크 토크", "Nm", 0, 0, 600, false, Src.obd(crank, 30, Src.U8, 600.0 / 255, 0))
            }, {
                // v3.4.5: 22ED01 d[18] × rpm × 5.3537e-5 [추정] — 정상 15/18쌍 평균 오차 2.27%, 과도기 3쌍 제외.
                num("flow", "순간 소모량", "L/h", 1, 0, 60, true,
                    Src.obd(flow, 0, Src.BE16, .05, 0),
                    Src.obdMul(baro, 18, Src.U8, 5.3537e-5, 0, "rpm", "OBD 22ED01 d[18] × 회전수 × 0.00005354 [추정]. 연료 분사량에서 순간 소모량을 근사합니다."),
                    Src.at(0x200, 0, Src.LE16, .04608, 0)),
                num("used", "총소모량", "L", 1, 0, 99, true, Src.app(Src.A_USED, "순간 소모량을 더함", "시동을 건 뒤 순간 소모량을 계속 더합니다. 계기판과 다르면 순간 소모량의 곱하기를 고칩니다.")),
                // 앱 계산과 계기판 값은 정의가 다른 지표라 항목(CSV 열)을 나누고 서로 대체하지 않는다(v3.0).
                num("eco", "시동 후 연비", "km/L", 1, 0, 99.9, true,
                    Src.app(Src.A_ECO, "거리 ÷ 총소모량", "시동 후 주행거리를 총소모량으로 나눕니다. 소모량을 받지 못한 구간의 거리는 뺍니다. 둘 중 하나가 없으면 —로 나옵니다.")),
                // 2026-12-28 실차 로그의 0x84D6 138건은 이 자리가 모두 0(값 없음)이었다.
                num("avg", "계기판 평균 연비", "km/L", 1, 0, 99.9, false,
                    Src.fixed(0x5D7, Src.F_AVG, .1, 0, "0x5D7", "계기판 평균", false, "계기판이 보내는 평균 연비 자리입니다. 지금까지 이 차에서는 늘 비어 있었습니다.")),
                num("dist", "주행거리", "km", 1, 0, 9999, true, Src.app(Src.A_DIST, "누적 거리와 속도로 계산", "시동을 건 때의 누적 거리를 뺍니다. 1 km보다 작은 자리는 속도로 채웁니다.")),
                new Item("time", "주행시간", "", 0, 0, 1e9, true, Item.TIME, Src.app(Src.A_TIME, "엔진이 켜진 뒤 시간", "시동을 건 때부터 셉니다. 신호 대기로 엔진이 잠깐 꺼져도 이어서 셉니다.")),
                new Item("left", "남은 연료", "L", 0, 0, 99, false, Item.LEFT,
                    Src.obd(fuel, 4, Src.U8, .5, 0),
                    Src.app(Src.A_LEFT, "넣은 양 − 쓴 양", "주유한 뒤 한 번 넣어 주면, 그다음부터 쓴 만큼 앱이 뺍니다.")),
                num("dte", "주행 가능 거리", "km", 0, 0, 1500, false, Src.fixed(0x5D7, Src.F_DTE, 1, 0)),
                // 22B002(7C6→7CE) d[6:9] BE24 = 계기판 누적 거리(km). 엿듣기에서 0x5D7/0x84ED가 없을 때 사용한다.
                num("odo", "누적 거리", "km", 0, 1, 999999, false, Src.fixed(0x5D7, Src.F_ODO_5D7, 1, 0), Src.fixed(0x84ED, Src.F_ODO_84ED, 1, 0),
                    Src.obd(fuel, 6, Src.BE24, 1, 0))
            }, {
                // 0x492 데이터 4번(0x8866)은 펌웨어에서 엔진 오일 온도(CrEmsEngOilTemp)라서 v2.9에서 DPF 잔량의 CAN 후보를 뺐다.
                num("soot", "DPF 잔량", "g", 1, 0, 99, false, Src.obd(soot, 7, Src.U8, .38824, 0)),
                // 22ED29 ECM 응답 d[0:2] BE ×0.15259 = DPF 총 황(Sulfur) 질량 mg (OBDb STINGER_DPF_TOT_SULFUR_MASS).
                num("sulfur", "DPF 황", "mg", 1, 0, 9999, false, Src.obd(sulfur, 0, Src.BE16, .15259, 0)),
                new Item("regen", "재생 여부", "", 0, 0, 1, false, Item.SELECT,
                    Src.obdFixed(dpf, Src.F_REGEN_TEMP, "OBD 22E0F1 (DPF 550°C 이상)", "OBD 22E0F1의 DPF 온도가 550°C 이상이면 재생 중으로 봅니다."),
                    // 0x492 데이터 5번의 하위 2비트는 펌웨어 이름이 DpfLampStat(경고등)이고 1=재생 중은 i30식 가정이다.
                    // 틀리면 재생 기록이 바뀌므로 자동으로 넘어가지 않고, 직접 골랐을 때만 쓴다.
                    Src.at(0x492, 5, Src.LO2, 1, 0).manual()).labels("재생 안 함", "재생 중", "재생인 값"),
                new Item("km", "재생 후 주행", "km", 0, 0, 9999, false, Item.SINCE,
                    Src.obd(since, 45, Src.BE24, .256, 0),
                    Src.app(Src.A_SINCE, "누적 거리에서 계산", "마지막 재생이 끝난 때의 누적 거리를 빼서 구합니다. Torque에서 본 거리를 넣으면 거기서부터 이어서 셉니다.")),
                num("dt", "DPF 온도", "°C", 0, 0, 1299, false, Src.obd(dpf, DPF_TEMP_AT, Src.U8, DPF_TEMP_MUL, DPF_TEMP_ADD)),
                num("dp", "DPF 차압", "hPa", 0, -100, 1100, false,
                    Src.obd(dpf, 31, Src.U8, 4.31373, -100),
                    Src.obd(since, 36, Src.U8, 4.31373, 0)),
                num("iat", "흡기 온도", "°C", 0, -50, 150, false, Src.obd(dpf, 20, Src.U8, .784314, -50), Src.at(0x547, 2, Src.U8, .75, -48)),
                // v3.4.5: 22ED01 d[7] × rpm ÷ 5067 [추정] — 능동 16쌍 평균 오차 2.28%(최대 8.65%).
                num("maf", "공기량", "g/s", 1, 0, 400, false,
                    Src.obd(maf, 0, Src.BE16, .01, 0),
                    Src.obdMul(baro, 7, Src.U8, 1.0 / 5067, 0, "rpm", "OBD 22ED01 d[7] × 회전수 ÷ 5067 [추정]. 실린더당 공기량에서 공기량(g/s)을 근사합니다."))
            },
            tyre,
            {
                // 22ED27: 이 차는 b6~b8(구식 배터리센서 자리)이 항상 0xFF다. b32~b37이 [전류·전압·온도] 16-bit 블록이다(빅엔디언).
                // 실차 로그(12-28·12-29): b32..33 부호있는/10 A, b34..35 /1000+6 V(0142와 0.1V 안에서 일치), b36..37 /2−40 °C.
                num("bv", "배터리 전압", "V", 1, 6, 18.75, false, Src.obd(bat, 34, Src.BE16, .001, 6), Src.obd(volt, 0, Src.BE16, .001, 0),
                    // 22B002(7C6→7CE) d[5] ÷12.8 = 계기 클러스터 전압(V). 엿듣기에서 BAT/0142가 없을 때 대체.
                    // 22ED01 d[19]는 22ED27 전압과 상관(r=0.94)은 있으나 전압 범위가 좁아 회귀 절편이 불안정하므로 v3.4.6에서 bv 출처로 쓰지 않는다.
                    Src.obd(fuel, 5, Src.U8, 1.0 / 12.8, 0),
                    Src.fixed(0x549, Src.F_BV, 1, 0)),
                num("ba", "배터리 전류", "A", 1, -327, 327, false, Src.obd(bat, 32, Src.BE16S, .1, 0), Src.fixed(0x549, Src.F_BA, 1, 0)),
                num("bs", "배터리 잔량", "%", 0, 0, 100, false, Src.obd(bat, 9, Src.U8, 1, 0), Src.fixed(0x549, Src.F_BS, 1, 0)),
                num("bt", "배터리 온도", "°C", 0, -40, 88, false, Src.obd(bat, 36, Src.BE16, .5, -40), Src.fixed(0x549, Src.F_BT, 1, 0)),
                num("bh", "배터리 수명", "%", 0, 1, 100, false, Src.obd(bat, 10, Src.U8, 1, 0), Src.at(0x549, 6, Src.LO7, 1, 0)),
                num("bc", "배터리 용량", "Ah", 0, 0, 200, false, Src.obd(bat, 20, Src.U8, 1, 0)),
                num("baro", "대기압", "hPa", 0, 600, 1100, false, Src.obd(baroStd, 0, Src.U8, 10, 0), Src.obd(baro, 9, Src.U8, 13.72549, 0), Src.at(0x545, 0, Src.HI5, 14.3076, 611.92)),
                num("out", "외기온", "°C", 0, -40, 85, false, Src.at(0x84D5, 0, Src.U8, 1, -40)),
                // 드라이브 모드: 내비로 들어오는 0x84FA(GwHuPe00) 바이트7 상위 니블(drivingModeStateNew).
                // LGE IVI GwHuPe00$DrivingModeStateNew 값: 0 COMFORT, 1 SPORT, 2 ECO, 3 SPORT+, 4 CUSTOM,
                // 5 SMART, 6 N MODE, 7 SNOW, 8 ECO+, 14 MODEFAIL, 15 INVALID. (이 차는 0/1/2/4/5가 온다.)
                num("drive", "드라이브 모드", "", 0, 0, 15, false, Src.at(0x84FA, 7, Src.HI4, 1, 0)),
                // v3.5.3: 연료 온도 [추정] — OBDb STINGER_FUEL_T(bix 216) = 22ED01 d[27] × 0.784314 − 50 °C.
                // 이미 60초마다 받는 22ED01 응답을 그대로 쓴다(추가 OBD 요청 없음). 12-31 3.3~10.4°C, 12-30 2.5~52.7°C.
                // 독립 연료온 센서 대조가 없어 [추정]으로 둔다.
                num("fuel", "연료 온도", "°C", 0, -50, 150, false, Src.obd(baro, 27, Src.U8, .784314, -50))
            },
            {
                // 엔진 OBD 표준 PID(v2.8). 2018 스팅어 2.2 디젤의 지원 비트맵에 지원으로 나온 값들.
                // 응답에서 서비스·번호(41 PID)를 뺀 데이터 기준. 실차 응답은 다음 주행 로그로 확인한다.
                num("load", "엔진 부하", "%", 0, 0, 100, true, Src.obd(load, 0, Src.U8, 100.0 / 255, 0)),          // 0104
                // 엔진 오일: 0x492(0x8866) 데이터 4번(CrEmsEngOilTemp, 내비 CAN 수동 수신). 자리는 펌웨어로 확인했고 ×0.75−40은 미검증이다.
                // v3.4.7: 정상·sniff 동일하게 0x492만 쓴다. 015C(이 차는 41 5C 00만 고정·무효)와 22E001(응답 0건·
                // 정상 모드 전용 능동 요청)은 v3.4.7에서 제거했다.
                num("oil", "엔진 오일", "°C", 0, -40, 215, false,
                    Src.at(0x492, 4, Src.U8, .75, -40)),
                num("thr", "스로틀 위치", "%", 0, 0, 100, false, Src.obd(thr, 0, Src.U8, 100.0 / 255, 0)),        // 0111
                // 22ED01 d[14]는 0149 가속 페달과 같은 원시값(유휴 37→14.51%, 08:47 73에서 2201A0 relAPP·rpm 상승)으로 보는 [추정] 대체.
                num("pedal", "가속 페달", "%", 0, 0, 100, false,
                    Src.obd(pedal, 0, Src.U8, 100.0 / 255, 0),      // 0149
                    Src.obd(baro, 14, Src.U8, 100.0 / 255, 0)),     // 22ED01 d[14] [추정]
                // 0159: (A×256+B)×10 kPa → ×0.1 bar. 유휴 약 300 bar, 최대 약 1600~2000 bar
                // v3.4.5 대체[추정]: 22ED01 d[5] × 10.1 bar (같은 시각 0159 3쌍 265.2/273.3/289.4 bar ↔ 26/27/29).
                num("rail", "레일 압력", "bar", 1, 0, 2000, false,
                    Src.obd(rail, 0, Src.BE16, 0.1, 0),           // 0159
                    Src.obd(baro, 5, Src.U8, 10.1, 0, "OBD 22ED01 d[5] × 10.1 bar [추정]. 0159 실측 3쌍과 대조해 근사합니다.")),
                // 015D: (A×256+B)/128 − 210 °
                num("inj", "분사 시점", "°", 1, -210, 302, false, Src.obd(inj, 0, Src.BE16, 1.0 / 128, -210)),   // 015D
                num("tq", "엔진 토크", "%", 0, -125, 130, false, Src.obd(tq, 0, Src.U8, 1, -125)),                // 0162 (A−125)
                // 013C: 이 차는 41 3C 01 8E(≈-0.2°C)만 고정이라 Model.none이 값 없음으로 본다.
                // 대체: 22ED03 ECM 응답 d[37](bix296)·d[38](bix304) ×4.7098+99 °C. 엿듣기에서도 몬스터게이지가 22ED03을 이미 요청한다.
                // v3.4.5: 22ED94 d[5]−21 = 22ED03 d[37] (100%) → 촉매 전단 온도 예비 대체 [추정].
                num("cat", "촉매 온도", "°C", 0, -40, 1300, false,
                    Src.obd(cat, 0, Src.BE16, 0.1, -40),                 // 013C
                    Src.obd(since, 37, Src.U8, 4.7098, 99),             // 22ED03 b37(센서1)
                    Src.obd(since, 38, Src.U8, 4.7098, 99),             // 22ED03 b38(센서2)
                    Src.obd(soot, 5, Src.U8, 4.7098, 0.0942, "OBD 22ED94 d[5]−21이 22ED03 d[37]과 같은 값(100%)임을 확인해 촉매 전단 온도로 환산 [추정]")),
                // 0178: b0=센서 지원 비트맵, b1..b2=센서1 (A×256+B)/10 − 40 °C
                // 대체(v3.4.4): 22ED03 d[38] = Exhaust temperature 2 upstream of DPF ×4.7098+99 °C (OBDb STINGER_EXH_T_2_UP_DPF).
                // v3.4.5: 22ED94 d[6]−21 = 22ED03 d[38] (100%) → 예비 대체 [추정].
                num("egt", "배기가스 온도", "°C", 0, -40, 1300, false,
                    Src.obd(egt, 1, Src.BE16, 0.1, -40),
                    Src.obd(since, 38, Src.U8, 4.7098, 99),
                    Src.obd(soot, 6, Src.U8, 4.7098, 0.0942, "OBD 22ED94 d[6]−21이 22ED03 d[38]과 같은 값(100%)임을 확인해 DPF 전단 배기온으로 환산 [추정]"))
            }
        };
        for (Item[] g : BY_GROUP) for (Item i : g) ALL.put(i.id, i);
    }

    private Items() {}
}
