# 대시보드 앱 (apps/)

2018 Kia Stinger 표준형 5세대 내비게이션(`LGE koecn`, TCC893X, Android 4.2.2 / API 17)용
대시보드 앱입니다. **ROM/부팅 훅은 [`../rom/`](../rom/)에, 앱은 이 폴더에** 분리되어 있습니다.

- 패키지: `com.stinger.dashboard`
- 런처 액티비티: `com.stinger.dashboard.MainActivity`
- 현재 릴리스: **v3.5.8 (versionCode 54)** — [`dashboard.apk`](dashboard.apk)
- APK SHA-256: `3F726DF5086421DAA39C67ECE2AA931D129FC28D29599FA6FD096E6991A59509`
- CoreTest: **1581 checks, 0 failed** (PC 계산 시험) — 응답 혼입·엿듣기·전체 CAN(0x316/0x329/0x492)·22xx 엿듣기 해독(2201A0 RPM·22ED29 황·22B002 전압/거리·22ED05 크랭크 토크·22ED03 촉매 온도 대체·22ED01/22E0F1 냉각수·22ED01 MAP/부스트·페달·22ED03 EGT·22E001 엔진오일 대체)·22ED01 d5 레일압·d7 공기량(rpm)·d18 연료량(rpm)·22ED94 d4/d5/d6 예비(v3.4.5)·d19 bv 제외·22ED05 d31 해석 보류(v3.4.6)·turbo 삭제·oil CAN 0x492 통일·UI 페이지 분류(v3.4.7)·멀티 테마(분석/F1/시계)·F1 가변 눈금·그래프(부스트·차압·배터리·공기량)(v3.4.8)·연료 시간 기준 필터·부스트 +2.0 bar·F1 차압 가변 눈금·ATMA 60초 재시도(v3.4.9)·`22ED05` d22 기어·원문 상한 뒤 `obd msg`(v3.4.10)·상세 로그 10분 제한(v3.4.11)·F1 1번 게이지+그래프 4개(BOOST·공기량·차압·배터리) 한 화면·추이(3분, 부하 fill·토크 선)·다이노(RPM 1000~4500·부하 3밴드 108셀 월 누적 CSV `dyno_YYYY-MM.csv`, hit≥3 표시, 부하 3종 저(파랑)/중(초록)/고(빨강) 동시 곡선, WOT(L3)는 1적중부터 표시·저중부하만 변속/급변 필터, 실선=마력·점선=토크, 상태바 없이 그래프 확대, 실시간 셀 흰 고리 반짝, 속도 2201A0 d[6] 우선(없으면 CAN), 주행·DPF 정보 2줄 라벨+큰 값, PS↔HP·Nm↔kgf·m 터치 전환, 2초 PID 박자로 log·drive·dyno 한꺼번에 저장) 3페이지 개편(v3.4.11)·공존 무송신(ATCFC0 필수·주기 무송신 엿보기·SNIFF 고정)·UI 강화(UiFx)·자동 화면(AutoShow)·출처 대체·연비 끊김 제외·하루 CSV·시동 중 OBD 미연결 60초 종료 시험 포함·v3.5.3 연료온도 타일·GEAR 2×2·DPF/주행정보 카드 통일·v3.5.4 ClusterTbt 거리/방향 보정·v3.5.5 접근 바 레벨·v3.5.6 퓨얼컷 표시·v3.5.7 타이어 카드(평균/편차) 시험·v3.5.8 HUD 목적지/닫기 조건·한 번 탭 카플레이 복귀·다이노 37×4(148셀)·3분 추이 3단 개편 시험
- 로그 재생 시험: 실제 `sig_*.csv` 22개 **511 checks, 0 failed** (`app/replay.ps1`; 12-30 v3.4.3 공존 세션 + 01-01 `sig_20270101.csv` 포함)
- 테마·화면 렌더 시험(`ThemeShot`): **229 checks, 0 failed, 0 layout problems**
- HW301 CarPlay HUD·클러스터 TBT 브리지(v3.4.12~v3.5.2): UDP 38888 `STG1` 경로 안내 HUD(오버레이·`hud.log`), 거리 단위 보완, F1 드라이브 모드 0~8 매핑 수정(9~15 유지)
- F1·클러스터 TBT 보정(v3.5.3~v3.5.7): 연료온도 타일(항목 53개·CSV 61열), GEAR 박스 2×2(부하량·마력·순간분사량·순간 토크), DPF/주행정보 카드 통일, 퓨얼컷 표시, 타이어 카드 평균/편차, `ClusterTbt` 거리 파싱·방향각 코드·접근 바 레벨(일반 350m·고속도로 1050m)
- HUD·F1 개편(v3.5.6~v3.5.8): HUD 목적지명 미전송(`F4 00 00` 클리어)·목적지 있을 때만 표시·목적지별 닫기 기억·한 번 탭 카플레이 복귀(`REORDER_TASKS`), 다이노 37 RPM 밴드×4 부하 밴드=148셀(고RPM 4250~5500 250 rpm, L1~L4 저/중/고/최고), 3분 추이 3단(속도+1분 평균연비 / 이벤트 띠 / RPM+토크·부스트)

## ⚠️ 내비 단독 OBD / P-CAN 한계와 MICOM 분석 (2026-12-29)

**스팅어 5세대 내비만으로는 RPM·냉각수·부스트·DPF·TPMS·배터리 같은 엔진/차량 데이터를 볼 수 없습니다.** 대시보드 앱은 **Bluetooth/USB OBD-II 어댑터**를 기본 데이터 경로로 사용합니다.

### 현재 내비가 직접 받는 기본 메시지
- `0x8610`: 속도, 시동/엔진 동작 상태
- `0x84D6`→`0x5D7`, `0x84ED`: 주행가능거리·누적거리
- `0x84D7`: 변속 레버, `0x84D5`: 외기온, `0x84FA`: 드라이브 모드
- 그 외 라디오 RDS(`0x8334`), 워치독 응답(`0x8181`) 등

### ADB 직결 실측 결과
- SD 훅의 구 `ADB_ON` 기능으로 내비에 ADB 연결(셸 `uid=2000`; root는 1회성 루트 프로브로만 확보).
- `micomd` UART에서 MICOM→IVI 수신 ID는 `0x8610`, `0x86f1`, `0x8334`, `0x8172`, `0x8181`, `0x821e`, `0x821f`, `0x8257`, `0x8350`, `0x84ee`뿐이고 **`0x88xx` 엔진 CAN은 0건**(엔진 공회전 약 790 rpm 상태 포함).
- IVI→MICOM `TMU_ASK_CAN_DATA(0x0723)`을 5개 ID 및 게이트 20개 CAN ID 전체에 전송했으나 **응답 0건**. `ASK_CAN_DATA(0x8222)`도 응답 없음.
- `/dev/can*` 없음. `ttyTCC2`는 `micomd`가 점유하는 MICOM UART뿐입니다.
- IVI 서비스(`DiagnosisService`, `ATCmdService` 등)에 엔진 OBD 조회 API는 없고, `ExtDiagCanNode.doDiagnosis()`는 로그만 찍는 스텁입니다. `com.lge.ivi.odex`에 `TMU_EVENT_P_CAN_DATA_EMS11=0x8861`·`EMS12=0x8862`·`EMS19=0x8866` 등 정의는 있으나 MICOM이 보내지 않습니다.

### MICOM 펌웨어 분석 (`MICOM_GATE_REPORT.md`)
- P-CAN High/Low는 배선도상 내비 커넥터 M09-B 2/9번에 물리 연결돼 있습니다. B-CAN은 1/8번.
- MICOM 5ck에는 `0x88xx` 포워더 36개가 있고, 그중 **20개가 `0xfedf2f9a`.bit2 게이트**로 막혀 있습니다. 이 bit2를 세팅하는 코드는 펌웨어에 없고, `0x0723` 핸들러도 빈 스텁입니다.
- **버전 표기 정정**: MICO 버전 바이트 `02 04 15`의 `0x15`는 10진수 21 → 실제 **02.04.21**입니다(`0xAE`=174 → `01.04.174`). 기존 “02.04.15” 표기는 잘못 읽은 것이며, 게이트 20개/패치 오프셋 분석은 실차 02.04.21 기준으로 유효합니다(스캔 40 hit = 20 ID).
- `0x88xx` payload는 원본 CAN ID 2바이트 + CAN 데이터 8바이트이고, IVI에는 `TmuEventPCanData*` 파서가 이미 존재합니다. 스케일·오프셋은 파서가 아니라 소비 앱/신호 DB 영역입니다.

### P-CAN 데이터를 내비로 받는 방법
1. **MICOM 펌웨어 패치 (유일한 내비 자체 소프트웨어 경로)**
   - 게이트 20개 분기 NOP(80B, 두 half) 또는 `0x5ce80`의 `set1 2`(8B), 또는 EMS11/EMS12/EMS19만 여는 최소 부분 패치(6곳 12B) 등이 분석돼 있습니다.
   - 게이트가 열리면 `0x88xx`로 **RPM·냉각수·부스트·엔진오일·FCO·ATF/기어 등 일부**가 내비로 올 수 있습니다.
   - **위험**: MICOM은 차량 게이트웨이 코어입니다. UART 전체 체크섬·동일 버전 재플래시·복구 절차를 벤치에서 검증하기 전에는 실차 플래시를 권하지 않습니다.
   - **한계**: 게이트를 열어도 **DPF(포집량·온도·차압·재생), TPMS, 배터리 IBS, MAF, 레일압력, 분사시점, EGT 등은 `0x88xx` 목록에 없어 여전히 OBD-II UDS가 필요**합니다.
2. **P-CAN 직접 탭 (하드웨어 우회)**
   - 내비 M09-B 2/9번 또는 OBD 포트에 CAN 트랜시버(ESP32 + CAN 모듈 등)를 물려 `0x316`·`0x329`·`0x492`를 직접 읽고 USB/BT/WiFi로 앱에 전달.
   - MICOM 플래시가 필요 없어 위험은 낮지만 배선 작업이 필요하고, 얻을 수 있는 값은 일부뿐이며 DPF·TPMS·배터리 등은 여전히 OBD가 필요합니다.
   - P-CAN에 실제 `0x316` 등 브로드캐스트가 흐르는지는 하드웨어 CAN 스니퍼로 최종 확인이 필요합니다.
3. **순정롬(SYST) 수정만으로는 불가**
   - SYST는 Android/IVI 영역만 바꿉니다. P-CAN 게이트와 `0x0723` 처리는 MICOM(V850) 펌웨어 영역이라 SYST의 `changebootpart.sh` 수정만으로는 열 수 없습니다.

### 결론
- **스팅어 5세대 내비 단독으로 완전한 OBD 대시보드를 만드는 것은 불가능**합니다. MICOM 게이트 패치를 해도 일부 엔진 값만 가능하고, DPF·TPMS·배터리·MAF·레일압력·EGT 등은 Bluetooth/USB OBD-II가 계속 필요합니다.
- 현재 대시보드가 Bluetooth OBD 어댑터를 추가해 동작하는 이유가 여기 있습니다.
- 최종 SD 훅은 정상 부팅에서 USB를 건드리지 않아 **CarPlay와 공존**하며, `ADB_ON` 기능과 USB OBD 권한 helper는 제거했습니다.
- 상세 로그·근거: [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0v·0w절, [`docs/VEHICLE_TEST.md`](docs/VEHICLE_TEST.md) 3-12절.

## 구성

```
apps/
├─ README.md                  이 문서
├─ dashboard.apk              빌드된 릴리스 APK
├─ app/                       Android 앱 소스 (Android SDK 프로젝트)
│  ├─ AndroidManifest.xml
│  ├─ build.ps1               CoreTest + APK 빌드/서명 (Windows PowerShell)
│  ├─ pctest.ps1              PC 화면 시험 (선택, android-tools/head-unit-fonts 필요)
│  ├─ replay.ps1              실제 차량 로그(sig_*.csv) 재생 시험 (PC)
│  ├─ src/                    앱 소스 (Java)
│  │  └─ com/stinger/dashboard/
│  │     ├─ core/             Android 비의존 계산 로직 (Items, Model, Obd, Poll, Elm, Sniffer, SniffGate, SniffRetry, UiFx, RpmTone, AutoShow, IgnWatch 등)
│  │     └─ *.java            화면·서비스·OBD/USB 연결·기록
│  ├─ test/CoreTest.java      PC 계산 시험
│  ├─ test/LogReplay.java     sig_*.csv OBD 원문 재생 시험
│  ├─ res/ assets/            리소스, 스팅어 엠블럼, MIT 고지
│  ├─ pc/ fake/               pctest용 Android 스텁과 가짜 Micom
│  └─ (out/, signing/)        빌드 산출물·서명 키 — 저장소에 포함하지 않음
├─ docs/
│  ├─ CHANGELOG.md            기능·변경 기록, OBD 요청표, 제약 (상세), 화면 상태(6절)
│  ├─ VEHICLE_TEST.md         실차 로그 검증 결과와 남은 과제
│  ├─ DOUBLE_OBD.md           다른 OBD 진단기 공존: 응답 혼입 파서 보강, ATMA 엿듣기, 로그 재생 시험, 실차 확인 항목
│  └─ v3.0/                   화면 상태 그림 14장 (PC 하니스 렌더, 예시 값)
└─ sd-card/
   ├─ stinger_log.sh          앱 로그를 SD카드로 자동 복사 (선택)
   ├─ LOG_COPY                빈 파일 — 있을 때만 로그 복사
   └─ README.md               SD카드 로그 복사 설정
```

SD 부팅 훅(`stinger_hook.sh`)은 ROM 영역인 [`../rom/build/stinger_hook_v2.sh`](../rom/build/stinger_hook_v2.sh)에
있습니다. 부팅 시 `dashboard.apk` MD5를 비교해 바뀐 경우에만 `pm install -r` 후 앱을 실행합니다.

## 기능 요약

- 화면(800×480): **주행, DPF, 에코, 타이어·배터리, 신호 확인/연결** (v2.5에서 정비 페이지 삭제). 화면별 상태와 그림은 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 6절, 그림은 [`docs/v3.0/`](docs/v3.0/)
- DPF 화면 부스트 게이지 눈금: **−0.8 ~ +1.6 bar** (실차 최대 1.53 bar, 최저 −0.44 bar; `010B` MAP 1바이트 255 kPa 상한 ≈1.54 bar)
- OBD-II 어댑터 직접 읽기(읽기 전용 서비스 `01`/`22`만 전송):
  - 블루투스 클래식 SPP ELM327 (예: Vgate iCar Pro 2S `Android-Vlink`, PIN 자동 입력 1234→0000)
  - USB OBDLink EX/FTDI — Android 4.2.2용 사용자 공간 USB-시리얼 드라이버(FTDI, CH340/341, CP210x, PL2303, CDC ACM)
- 표시 값 52개(CSV 60열):
  - 회전수, 속도, 기어 단수, 변속 레버, 락업 클러치, 냉각수, 미션오일, 엔진 오일, 크랭크 토크(22ED05, [추정·강함])
  - 부스트 = 표준 `010B` MAP − `0133` 대기압 (bar), 공기량 MAF `0110` (g/s), 순간 소모량, 총소모량, 시동 후 연비(앱 계산), 계기판 평균 연비(0x5D7), 주행거리, 주행시간
  - DPF 잔량, DPF 황(OBD `22ED29`, v3.4.1), 재생 여부(OBD `22E0F1` DPF 온도 ≥550°C), 재생 후 주행, DPF 온도, DPF 차압, 흡기 온도
  - TPMS 4바퀴 공기압·온도(뒤 왼쪽/뒤 오른쪽 순서, 정차 중 마지막 값 유지), 배터리 22ED27 b32~b37의 전압·전류·온도·잔량·수명·용량(`0142`·22B002 d5 대체), 대기압, 외기온, 드라이브 모드
  - 엔진 그룹 9개(v2.8 표준 PID에서 v3.4.7 turbo 삭제): 부하 `0104`, 오일 `0x492`(CAN, 정상·sniff 공통), 스로틀 `0111`, 페달 `0149`, 레일 압력 `0159`, 분사 시점 `015D`, 토크 `0162`, 촉매 온도 `013C`(v3.4.2부터 무효 시 `22ED03` d37/d38 대체), 배기가스 온도 `0178`(v3.4.4부터 없을 때 `22ED03` d38 근사 대체[추정]). 터보 회전수 `0174`는 v3.4.7에서 항목 자체를 삭제
- 내비 메시지(`0x8610`·`0x84D6`·`0x84ED`·`0x84D7`·`0x84D5`·`0x84FA`)로는 속도·시동/엔진 상태·누적거리·주행가능거리·변속 레버·외기온·드라이브 모드 코드만 받습니다.
  0x5D7의 평균 연비 자리는 2026-12-28 로그 138건 모두 0이었고, 엔진 CAN(`0x88xx`)은 오지 않습니다. 그래서 RPM·냉각수·부스트·DPF·TPMS 등은 OBD 어댑터가 필요합니다.
- v3.3 기본 출처는 OBD이고 `0x88xx`를 거치는 CAN(0x316·0x329·0x492·0x200·0x111·0x112·0x545·0x547·0x549·0x593)은 뒤의 대체입니다(0x492 `DpfLampStat`은 직접 고를 때만). 엿듣기(ATMA ALL) 중에는 11비트 CAN에서 직접 받은 0x316(RPM)·0x329(냉각수)·0x492(부스트·엔진오일)가 대체 출처로 들어옵니다. `시동 후 연비`와 `계기판 평균 연비`는 별도 항목·CSV 열이며 서로 대체하지 않습니다.
- 다른 OBD 진단기 공존(v2.2~v3.3): 응답에 남의 프레임이 섞이면 즉시 능동 요청을 멈추고 ELM327 `ATMA`로 엿듣습니다. v3.3은 `ATCM000`(마스크 0)으로 모든 CAN ID를 통과시켜 **전체 11비트 CAN(ATMA ALL)**을 받습니다(이를 거절하면 `ATCRA`(인자 없음)/`ATAR` → 7EX → 7E8, 버퍼 넘침이 잦으면 7E8로 좁힘).
  다른 OBD 통신이 10초 끊기면 능동 요청 1회 재시도(연속 충돌 시 20→40→60초). 엿듣기 중 OBD 7E0~7EF 응답과 일반 CAN 0x316(RPM)·0x329(냉각수)·0x492(부스트·오일)를 같은 값 자리에 넣고, OBD·일반 11비트 CAN 원문을 `obd raw`로 남깁니다(연결당 12000줄 상한, 상한 도달 시 한 줄 기록; v3.4.10부터 상한 뒤 완성 메시지를 `obd msg <CMD> <HEX>`로 key별 1초 1개·최대 30000줄 기록). 상세·실차 확인 항목은 [`docs/DOUBLE_OBD.md`](docs/DOUBLE_OBD.md)
- UI 강화(v2.3~v3.0): `신호 확인 → 연결`에서 `UI 강화`를 켜면 수치에 따라 바와 숫자가 강조됩니다(기본 꺼짐, 설정 저장).
  RPM 오름(주황)/내림(파랑)/고회전(빨강), 부스트·DPF 잔량 바 구간 색과 끝 띠·잔상(둘 다 막대 색을 따라감), 냉각수 정상 85~95°C 밖 강조, 에코 화면 등급 색·막대 강조.
  디젤 기준: RPM 2200부터 주황·3000부터 빨강(색은 1초 유지), DPF 잔량 12 g 초과 주황·16 g(재생 시도선)부터 빨강, 냉각수 85~95°C 정상.
- 자동 화면(v2.4~v3.0): `신호 확인 → 연결`에서 켜고 **10초 안에 다른 페이지로 이동하거나 10초가 지나면** **주행 → DPF → 에코 → 타이어**를 5초마다 순환합니다.
  순환 중 사용자가 페이지를 고르면 즉시 그 페이지로 가고 자동 화면이 꺼집니다. 다른 페이지에서의 10초 유휴 시작은 없고, 시동을 켤 때마다 꺼진 상태로 시작합니다(v2.6). 화면 갱신은 4fps(0.25초)이며 막대는 실제 경과 시간으로 부드럽게 움직입니다.
- 시동 중 OBD(Bluetooth/USB)가 연결되지 않은 상태가 **60초 연속**이면 앱을 종료합니다(v3.4, 연결되면 리셋·끊기면 다시 60초·시동 OFF면 취소, `DashService`는 `START_NOT_STICKY`).
- 엿듣기 응답 해독(v3.4.1): `2201A0` d[4:6]÷4 RPM 대체, `22ED29` DPF 황(mg), `22B002` d[5] 계기전압·d[6:9] 누적거리 대체, `22ED05` d[30] 크랭크 토크[추정] Nm. `22B004`는 미확인이라 쓰지 않습니다. `시동 후 연비`/`계기판 평균 연비` 대체 규칙과 OBD 우선 기본 출처는 그대로입니다.
- OBD 공존(v3.4.3): 차량 OBD에 내비용·몬스터게이지용 어댑터가 함께 있을 때, 연결 직후 600ms 무송신 엿보기(`ATCFC0` 필수)와 주기 엿보기(초기 3분 4초마다, 이후 15초마다)로 상대 OBD 요청을 감지하면 그 연결은 `ATMA` 엿듣기 고정(무송신, 능동 재시도 없음)으로 전환합니다. `ATCFC0` 거부/ATMA 실패 시에는 무송신 대기(`SILENT`)로 남아 상대 RPM 깨짐을 막습니다. 감지 후에는 상대가 요청하지 않는 표준 PID가 빈칸일 수 있습니다. 12-30 08:47 실차에서 초기 엿보기가 몬스터게이지 `7E1032201A0` 요청을 감지해 `엿듣기 고정(무송신)`로 전환, 이후 우리 앱 `obd rx`/`probe` 0건을 확인했습니다.
- 엿듣기 값 보강(v3.4.4): `22ED01` d[11]·`22E0F1` d[8] 냉각수(×0.784314−50 °C, `0105`와 652쌍 평균 오차 1.42°C), `22ED01` d[25] MAP(×13.72549 hPa)−대기압 부스트(40쌍 평균 오차 0.0088 bar), `22ED03` d[38] 배기가스 온도 근사 대체[추정], `22ED01` d[14] 가속 페달 대체[추정]. 일반 모드에서 `22E001` d[34]/1.3333−48 엔진 오일 대체[미확인] 30초 요청 추가(v3.4.7에서 제거). 항목별 정상/sniff 표는 [`docs/SNIFF_PIDS.md`](docs/SNIFF_PIDS.md).
- 엿듣기 잔여 바이트 보강(v3.4.5): `22ED01` d[5]×10.1 bar → `rail`[추정](0159 3쌍 대조), d[7]×rpm÷5067 → `maf`[추정](16쌍 평균 오차 2.28%), d[18]×rpm×5.3537e-5 → `flow`[추정](정상 15/18쌍 2.27%, `used`·`eco`에도 적산), d[19]는 `bv` 예비에서 제외(v3.4.6, 참고용). `22ED94` d[4]/d[5]/d[6]을 `cool`/`cat`/`egt` 예비로 추가. `Src.obdMul`로 rpm 곱셈 지원.
- 부팅 훅 최종 정리(2026-12-29, APK 변경 없음): ADB_ON 기능·test 훅·root 프로브·USB OBD helper 제거. 정상 부팅에서는 USB를 전혀 건드리지 않고(`host already ok`), 이전 ADB_ON 잔여 상태만 부팅 초기에 1회 정리합니다. `stinger_log.sh`와 대시보드 앱 설치·실행은 유지합니다. SD에서 `ADB_ON`을 삭제하고 `stinger_hook.sh`를 최종 훅(SHA-256 `68A610CE…`)으로 교체했습니다. 상세는 `docs/CHANGELOG.md` 0w절
- ADB 직결 진단(2026-12-29, APK 변경 없음): MICOM UART에서 `0x88xx` 0건, `TMU_ASK_CAN_DATA(0x0723)`·`ASK_CAN_DATA(0x8222)` 응답 없음, IVI 서비스에 엔진 OBD 경로 없음. 실차 MICOM은 02.04.21이며 MICO 버전 바이트 `02 04 15`의 `0x15`=21(10진)이라 기존 “02.04.15” 표기는 오류(게이트 분석 자체는 실차 02.04.21 기준 유효). 상세는 `docs/CHANGELOG.md` 0v절
- 주행 기록 CSV(2초마다, 시동 끄면 저장)는 **하루 한 파일** `drive_yyyyMMdd.csv`에 이어 쓰고(항목이 바뀐 업데이트면 `_2` 새 헤더), 신호 원본 로그도 하루 한 파일 `sig_yyyyMMdd.csv`(8MB 초과 시 `_2`). SD카드 자동 로그 복사(`sd-card/`)
- 2단계 플로팅 진입점: 대시보드가 앞에 없을 때 DPF 값이 없으면 스팅어 엠블럼 아이콘, 값이 들어오면 DPF 미니 창
- USB 권한 도우미 `UsbGrant`(과거 루트 부팅 훅이 실행) — 이 내비에 USB 권한 창이 없어 LGE `IUsbManager.getDeviceList(Bundle)`로 OBDLink EX 권한을 앱 UID에 부여했으나, 최종 SD 훅(0w절)에서 제거했습니다. 현재 배포 훅에서는 Bluetooth OBD를 사용합니다.

### 요청 폴링 타임테이블 (v3.4.9 기준, 부스트 항목 켜짐 기준)

- **빠른 순환(매 바퀴, 실제 약 0.6~0.9초)**: `010C` RPM, `010B` MAP(부스트), `0110` MAF, `015E` 연료소모율,
  `22E0F1` DPF 차압·온도·흡기온·재생 판정·냉각수 대체(`d[8]`, v3.4.4), `0104` 엔진 부하(v2.8)
  - DPF 온도와 차압은 같은 `22E0F1` 응답에 있어 함께 갱신됩니다(차압을 빠르게 하면 온도도 같이 빠름).
- **느린 요청(빠른 한 바퀴마다 하나)**:
  - `2201A0` 미션오일·기어·락업·RPM 대체(`d[4:6]`, v3.4.1) — 3초
  - `0105` 냉각수 — 10초
  - `22C00B` TPMS — 30초
  - `22ED27` 배터리 전압·전류·잔량·온도·수명·용량 — 30초
  - `22ED05` 크랭크 토크[추정·강함] — 30초 (v3.4.1)
  - `0142` 제어기 전압 — 30초 (22ED27 전압이 무효일 때 대체)
  - `22ED94` DPF 잔량·냉각수/배기온 예비(`d[4]`/`d[5]`/`d[6]`, v3.4.5) — 60초
  - `22ED29` DPF 황 — 60초 (v3.4.1)
  - `0133` 대기압(기본), `22ED01` 대기압·냉각수·페달·MAP·레일압·공기량·연료량 대체(`d[9]`/`d[11]`/`d[14]`/`d[25]`/`d[5]`/`d[7]`/`d[18]`, v3.4.4·v3.4.5) — 60초
  - `22B002` 연료 잔량·계기전압/누적거리 대체 — 60초 (최근 5표본 중앙값 + v3.4.9 시간 기준 0.5L/분 제한)
  - `22ED03` 재생 후 주행·차압 대체·촉매·배기가스 온도 대체(`d[37]`/`d[38]`, v3.4.2·v3.4.4 [추정]) — 2분
  - `0159` 레일 압력 — 15초 (v2.8)
  - `0111` 스로틀 위치, `0149` 가속 페달, `0162` 엔진 토크, `0178` 배기가스 온도 — 30초 (v2.8; `015C`·`0174`는 v3.4.7에서 제거)
  - `015D` 분사 시점, `013C` 촉매 온도 — 60초 (v2.8)
- 연결 때 1회: `0100/0120/0140/0160` 지원 PID 비트맵과 v3.2의 `22ECD0` 원문 probe(값에 쓰지 않음, 2018 차량 REFUSED 31). `22E003`·`22E021`은 2018 차량에서 `REFUSED 31`이라 보내지 않음.
- 상세 표와 변경 기록은 [`docs/CHANGELOG.md`](docs/CHANGELOG.md), 실차 검증은 [`docs/VEHICLE_TEST.md`](docs/VEHICLE_TEST.md) 참고.

## 빌드

필요 환경:

- Windows + PowerShell 5.1 이상
- JDK 21 (`C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot` — `apps/app/build.ps1` 상단 `$jdk` 경로)
- `android-tools/`를 저장소 루트에 준비:
  - `android-tools/android-4.2.2/android.jar`
  - `android-tools/android-14/` (aapt2, zipalign, lib/d8.jar, lib/apksigner.jar)

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\apps\app\build.ps1
```

- `apps/app/build.ps1`은 CoreTest 실행 → 컴파일/d8 → aapt2 link → zipalign → apksigner(v1 JAR 서명) 순서로 진행합니다.
- 서명 키 `apps/app/signing/dashboard.keystore`, `password.txt`가 없으면 처음 한 번 자동 생성합니다.
  **서명 키와 비밀번호는 저장소에 커밋하지 않습니다.** (`.gitignore` 처리)
- 결과: `apps/app/out/dashboard.apk` 및 `apps/dashboard.apk` (스크립트가 상위 `apps/`로 복사)
- 빌드마다 `build.ps1`의 `$code`(versionCode)와 `$name`(versionName)을 올리며, 기존 앱 위에 덮어 설치하려면
  같은 서명 키를 계속 써야 합니다.

PC 화면 시험(선택): `powershell -ExecutionPolicy Bypass -File .\apps\app\pctest.ps1`
(`android-tools/head-unit-fonts` 필요. Bluetooth/USB 스텁이 없어 현재 빌드 검증은 CoreTest와 `replay.ps1`로 수행)

실제 차량 로그 재생 시험: `powershell -ExecutionPolicy Bypass -File .\apps\app\replay.ps1` (기본 `E:\StingerDash\log`, 다른 로그는 `-Logs`로 지정)

## 설치

1. SD카드 루트에 [`dashboard.apk`](dashboard.apk)를 복사 (또는 직접 빌드한 APK)
2. SD카드 루트에 [`stinger_hook.sh`](../rom/build/stinger_hook_v2.sh) (V2)를 둠
3. SD카드를 꽂고 내비 부팅 → 훅이 MD5 비교 후 필요할 때만 `pm install -r` 실행, 매 부팅 `MainActivity` 시작
4. 앱 로그·주행 기록을 SD로 자동 복사하려면 [`sd-card/`](sd-card/)의 `stinger_log.sh`, `LOG_COPY`도 SD카드 루트에 둠

ADB가 켜진 개발 모드에서는 `adb install -r dashboard.apk`로도 설치할 수 있습니다. 자세한 절차는 루트 [`../INSTALL.md`](../INSTALL.md).

## 하드웨어 / 제약

- 블루투스: 클래식 SPP ELM327 (BLE 전용 어댑터 불가). 이 내비는 PIN 입력창이 없어 앱이 `PAIRING_REQUEST`에서
  `setPin("1234")`(다음 재시도 `0000`)을 자동 입력합니다. CarPlay/Android Auto 연결 중이면 LGE 펌웨어가 페어링을 취소합니다.
- USB: OBDLink EX(FTDI) 확인됨. 최종 SD 훅(2026-12-29)에서 `ADB_ON` 기능과 USB OBD 권한 helper(`usb_grant_loop`)를 제거했습니다. USB OBD를 다시 쓰려면 helper를 별도로 복원해야 하며, CarPlay 동글과 같은 USB 포트를 동시에 쓸 수 없습니다.
- 같은 OBD 버스에 다른 진단기(폰 앱 등)가 동시에 요청하면 응답이 섞여 멀티프레임 값이 깨질 수 있습니다. v2.2에서는 응답 혼입을 감지하면 능동 요청을 멈추고 ATMA로 엿들어 피하고,
  v3.0에서는 ATMA가 스스로 끝날 때 재시도를 제한(1초·3초 → `7E8` → 중단)합니다. v3.3은 기본으로 전체 CAN(ATMA ALL)을 받아 0x316 RPM 등을 읽고 `obd raw`를 남깁니다. ATMA ALL 수용·0x316 원문·버퍼 한계·복귀는 실차 검증이 필요하며, 같은 PID/DID를 동시에 묻는 경우는 구분할 수 없습니다.
- DPF 재생 판정은 `22E0F1` DPF 온도 ≥550°C 추정입니다(실제 재생 플래그 DID 미확인, 로그 최고 372°C라 재생 구간 미검증). `0x492` `DpfLampStat`은 자동 대체로도 쓰지 않습니다.
- v3.3 기준 0x88xx 엔진 CAN은 오지 않아 엔진·DPF·타이어·배터리 값은 OBD(또는 엿듣기 중 일반 CAN 0x316/0x329/0x492)가 필요합니다. `0x545·0x547·0x549·0x593`은 게이트 20개 목록에 없는 메시지라 게이트를 열어도 오지 않습니다.
- `22E003`(목표/실제 부스트 업스트림), `22E021`(터보 게이지·VGT/웨이스트게이트 듀티)은 OBDb/Kia-Stinger 정의상
  후보이나 이 2018 차량에서는 `REFUSED 31`로 확인되어 값에 쓰지 않습니다.
- 차량 로그·서명 키·순정 펌웨어/지도 데이터는 저장소에 포함하지 않습니다.

## 참고 / 라이선스

- 이 저장소의 개인 작성 코드와 문서는 루트 [`../LICENSE`](../LICENSE) (MIT)를 따릅니다.
- i30 PD Dashboard / Veloster N Dashboard (MIT)의 신호 환산식·아이디어를 참고했으며, 고지는
  [`app/assets/NOTICE.txt`](app/assets/NOTICE.txt)와 루트 [`../NOTICE.md`](../NOTICE.md)에 있습니다.
- Stinger 2.2 디젤 UDS/DID 정의 일부는 **OBDb/Kia-Stinger** (CC BY-SA 4.0, https://github.com/OBDb/Kia-Stinger), 부스트 MAP·냉각수 후보 자리 확인에는 OBDb Kia K5 signalset(CC BY-SA 4.0)을 참고했습니다.


## v3.5.6~v3.5.8 요약 (versionCode 52~54, 2027-01-02)

- **v3.5.6~v3.5.7 HUD 표시 조건·목적지 텍스트 정리**: 클러스터 목적지명(`F4` + UTF-16LE)을 보내지 않고 안내 시작/종료 시 `F4 00 00` 클리어만 전송. 대시보드 HUD 위젯은 `Hud.Snap.destination`이 비어 있으면 표시하지 않는다. 두 번 탭 닫기는 목적지별로 기억해 같은 목적지의 다음 회전/도로 변경에는 다시 뜨지 않고, 다른 목적지 검색·경로 3초 이상 종료 뒤 새 안내에 다시 표시. 대시보드로 돌아오면(닫지 않은 경우) 다시 표시.
- **v3.5.8 HUD 한 번 탭 → 카플레이 복귀** (code 54): 320ms 안에 두 번째 탭이 없으면 실행 중인 카플레이 작업(`carplay` 포함 activity 또는 `com.lge.auto.app/`)을 `moveTaskToFront`로 앞으로 가져오고, 없으면 `com.lge.auto.app` 런치 인텐트로 실행(`REORDER_TASKS` 권한 추가). 두 번 탭은 기존대로 목적지 안내 닫기, 드래그는 이동.
- **v3.5.8 F1 3번(다이노)**: 4000 rpm 이하 100 rpm 31칸(1000~4000) + 4000 초과 250 rpm 6칸(4250~5500) = 37 RPM 밴드, 부하 4밴드(L1 0~50 미만·L2 50~80 미만·L3 80~90 미만·L4 90~100) = 148셀(CSV 148줄). L1/L2는 `hit_count>=3`·변속/급변 필터, L3/L4(부하 80% 이상)는 `hit_count>=1`·필터 면제(`Dyno.highLoad`). 색 파랑/초록/주황/빨강, 범례 `저·중·고·최고`. x축은 4250 이상 데이터가 있을 때만 고RPM 밴드까지 확장(`Ui.dynoXMax`/`Ui.dynoX`). 예전 108줄/111줄 CSV는 고RPM 밴드를 합치고 예전 L3(80~100)를 새 L4로 합쳐 읽음.
- **v3.5.8 F1 2번(3분 추이)**: 부하 그래프를 빼고 세로 3단(위=속도 시안 막대+1분 구간 평균연비 초록 선·현재 1분 평균 가로선, 가운데=이벤트 정보 띠(연료차단 초록/WOT 빨강/DPF 재생 부드러운 빨강, 범례), 아래=RPM 앰버 막대+부스트 흰 선+토크 보라 선). 막대는 2px 막대+1px 간격 220칸 고정, 헤더 3행(현재 값 / 최대·평균 / 3분 요약·코칭).
- **검증**(2027-01-02 재실행, 빌드 안 함): CoreTest **1581 checks, 0 failed**, 로그 재생 **511 checks, 0 failed**(22개 파일), ThemeShot **229 checks, 0 failed, 0 layout problems**. 버전 versionCode 54 / versionName 3.5.8, APK **210,233 bytes**, SHA-256 `3F726DF5086421DAA39C67ECE2AA931D129FC28D29599FA6FD096E6991A59509` (MD5 `5AFAA0DBF7CF04EF2CDED48CA7BC8EF6`). 같은 소스 임시 빌드로 `classes.dex`·`AndroidManifest.xml`·`resources.arsc`·ZIP 엔트리 일치 확인. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) v3.5.6~v3.5.8 절.

## v3.5.3~v3.5.7 요약 (versionCode 49~53, 2027-01-01~02)

- **v3.5.3** (code 49): F1 왼쪽 아래 타일 4개(미션오일·냉각수·흡기/외기·연료온도). 연료온도는 OBD `22ED01` d[27] × 0.784314 − 50 °C [추정](OBDb `STINGER_FUEL_T`), 이미 받는 22ED01 응답을 써서 추가 요청 없음. 항목 52→53(`fuel`), 주행 CSV 60→61열(헤더 변경으로 새 `_2` 파일). GEAR 박스 2×2(윗줄 부하량·마력, 아랫줄 순간분사량·순간 토크), `락업 ON`을 기어 위로. DPF/주행정보 카드 `f1KvStack`(라벨 위·값 아래 22px) 통일, 주행거리 100 km 이상 정수 표시.
- **v3.5.4** (code 50): 클러스터 TBT(`0x4d1`) 보정 — `core/ClusterTbt.java` 추가(`parseDistance`로 HUD 표시 문자열 `7.8km`/`540m` 파싱), 방향각 코드(직진 0x00·우측살짝 0x06·우회전 0x0C·우측급 0x12·좌측급 0x1E·좌회전 0x24·좌측살짝 0x2A), 경로 로딩(3)·탐색(4) 숨김, 0(경로 없음) 2초 디바운스, 같은 `d1` 프레임은 내용이 바뀔 때만 전송. 앱 HUD도 로딩 상태 제외·2초 숨김 유지.
- **v3.5.5** (code 51): 우측 세로 바를 남은 거리 비율 레벨로 복원(`ClusterTbt.barLevel()` 0..10, 일반 350m·고속도로 1050m, 도로명/램프 회전 22·23·52·53으로 고속도로 판정). F1 그래프 카드 4개(BOOST·공기량·차압·배터리) 제목·값·단위·여백·모서리 통일.
- **v3.5.6** (code 52): F1 GEAR 박스 위 `락업 ON/OFF` 옆에 `퓨얼컷 ON/OFF`. 새 PID 없이 `speed ≥ 0.5 km/h && flow < 0.05 L/h`(분석>에코 연료 차단과 같은 조건)로 판정, D8 78→86px.
- **v3.5.7** (code 53): F1 타이어 카드 정리 — 공기압 16→22px·소수 1자리, 온도 11→13px, 헤더 `psi / °C`와 `평균 N.N psi · 편차 N.N`(`Ui.f1TireSummary`). 새 PID·항목·CSV 열 없음.
- **검증**(2027-01-02 재실행): CoreTest **1558 checks, 0 failed**, 로그 재생 **511 checks, 0 failed**(22개 파일), ThemeShot **224 checks, 0 failed, 0 layout problems**. 버전 versionCode 53 / versionName 3.5.7, APK **206,465 bytes**, SHA-256 `4BC2E84B6A66481FC4B25118748CCE8C7864FEF8EB71515ED57ED424C83FFA8F` (MD5 `28576CBF7B943D9F257AEA47DFB98403`), 같은 소스 재빌드로 `classes.dex`·`AndroidManifest.xml`·`resources.arsc` 일치 확인. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) v3.5.3~v3.5.7 절, [`docs/SNIFF_PIDS.md`](docs/SNIFF_PIDS.md).

## v3.5.2 요약 (versionCode 48, 2026-12-31)

- **HW301 CarPlay 경로 안내 HUD**(v3.4.12·v3.5.0): UDP 38888 `STG1` iAP2 Route Guidance(`0x5201/0x5202/0x5204`)를 `core/Hud.java`가 파싱하고, `HudLink`가 받아 `HudWindow` 오버레이(248×100, 드래그 이동·두 번 탭 닫기, 대시보드가 앞일 때만)로 표시한다. `HudBridge`가 `0x4d1`/`0x4e0`/`0x4d0` 클러스터 TBT 메시지로 전달하고 `hud.log`에 기록한다. 노래 정보는 파서·로그만 유지하고 위젯은 뺐다.
- **HUD 거리 단위 보완**(v3.5.1): 거리 문자열이 단위 없는 숫자(`7`)면 단위 TLV(`0x000C`/`0x5202` units)로 `km`/`mi`/`m`/`yd`/`ft`를 붙여 `7km`처럼 표시한다.
- **F1 드라이브 모드 표시 수정**(v3.5.2): LGE IVI `GwHuPe00$DrivingModeStateNew`(0x84FA d[7] 상위 니블) 매핑을 `0 COMFORT, 1 SPORT, 2 ECO, 3 SPORT+, 4 CUSTOM, 5 SMART, 6 N MODE, 7 SNOW, 8 ECO+`로 정정. 9~14(예약·MODEFAIL)·15(INVALID)는 직전 유효값 유지.
- **검증**: CoreTest **1506 checks, 0 failed**, 로그 재생 **487 checks, 0 failed**(21개 파일), ThemeShot **215 checks, 0 failed, 0 layout problems**. 버전 versionCode 48 / versionName 3.5.2, APK **204,722 bytes**, SHA-256 `61FD748FDA5EFC4C33AF2BBCC1134CA16A4AFCC368F81BC8E77A07CB9CF7EA58` (MD5 `94F2D11B3266E72389F7BE7DE2709CC2`). 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) v3.4.12~v3.5.2 절, [`../hud.md`](../hud.md).

## v3.4.11 상세 로그 10분 제한 요약

- **SD 부하**: 주행 CSV 50분≈0.4MB, 하루 sig≈5.9MB, SD 여유 19.6GB, 120초 증분 복사 → 부하 작음.
- **변경**: `obd raw`/`obd msg` 상세 로그만 연결당 첫 raw 줄부터 10분(`ObdLink.DETAIL_MS=600000`) 제한. 도달 시 `obd 상세 로그 10분 제한 도달 → 이 연결의 원문/요약 기록 중단` 1줄. 10분 안에서도 raw 12000줄 뒤 `obd msg`(1초/key·최대 30000줄).
- **유지**: 주행 CSV(전체 주행), 이벤트 로그, sniff 고정 규칙. 연결 새로 맺으면 10분 다시 셈.
- **검증**: CoreTest **1241 checks, 0 failed**, 로그 재생 **487 checks, 0 failed**, ThemeShot **154 checks, 0 failed**. 버전 versionCode 36 / versionName 3.4.11, APK SHA-256 `3698960BC00055639C3B39536BDFC5F310F2C9A6528073578C2F981473984DCD`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zh절.

## v3.4.10 저녁 로그 재점검 요약

- **v3.4.9 검증**: 저녁 20:47~21:37(1,525행·62.68 km)에서 `left` 0.5L 이상 변동 0회(오후 1,251회), 49.0→45.874L(-3.126L) vs used 3.014L.
- **`22ED05` d[22] = 기어 단수[검증]**: `2201A0` d[21]과 162쌍 중 160쌍 일치(0=P/N, 1=1단, 2=2단). d[27]은 6~10 상태[미확인].
- **원문 상한 보완**: `obd raw` 12000줄 상한(20:48:51, ~100초) 뒤 완성 OBD 응답을 `obd msg <CMD> <HEX>`로 key별 1초 1개·최대 30000줄 기록(`ObdLink.logCompactMsg`, CAN 송신 없음).
- **저녁 실측**: rail 최대 1696.8 bar, boost 1.716 bar, `ctq` 437.647 Nm, flow 29.282 L/h, `maf` 134.269 g/s(d[7]=255 포화 17표본 추가·합계 38), dp 145.9 hPa, soot 3.88→7.38 g.
- **검증**: CoreTest **1241 checks, 0 failed**, 로그 재생 **487 checks, 0 failed**, ThemeShot **154 checks, 0 failed**. 버전 versionCode 35 / versionName 3.4.10, APK SHA-256 `731BE83CA50650C686C168B33BCCA68D8E253D880DBA960B656754B76ACB858B`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zg절.

## v3.4.9 실차 로그 분석 반영 요약

- **12-30 오후 로그**: `drive_20261230_3.csv` 3,546행·60열(15:21~19:15), sniff 고정(우리 `obd rx`/`probe` 0건). 최고 138 km/h·부스트 1.757 bar·레일 1545.3 bar·`ctq` 437.647 Nm·DPF 재생 15:47:52~16:05:30(DPF 663.7°C·차압 171.8 hPa·soot 0.0)·TPMS 33.8~38.6 psi/8~21°C.
- **연료 잔량**: 엿듣기 22B002 1~2Hz에서 `left` 45.5~56.5L 출렁임(≥0.5L 변동 1,251회) → `Model.fuelSample` 시간 기준 0.5L/분 제한(간격 60초 이상은 표본당 0.5L).
- **UI**: 분석 DPF 부스트 게이지 −0.8~+2.0 bar, F1 차압 그래프 60~300 hPa 가변(60부터 20 단위).
- **공존**: 18:29 `7E804410C0C58` 26초 12,000줄 폭주로 ATMA 6회 자가 중단 → 영구 SILENT 대신 60초 무송신 대기 뒤 ALL 필터 재시도(CAN 송신 없음).
- **신호**: `22ED05` d[22] P/N=0·D=1 후보, d[4] 0~255, d[27] 6/7/8 상태; `maf` 대체는 고부하 d[7]=255 포화로 하한값 가능[추정].
- **검증**: CoreTest **1241 checks, 0 failed**, 로그 재생 **487 checks, 0 failed**(21개 파일), ThemeShot **154 checks, 0 failed, 0 layout problems**. 버전 versionCode 34 / versionName 3.4.9, APK SHA-256 `16149F8DF66D0315A7DE0710D13A534ED3EFA8F32C7A83E3AC407E0710954E85`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zf절.

## v3.4.8 멀티 테마 요약

- **테마 3종**(`core/Theme.java`): 분석 테마(기존 5탭: 주행·DPF·에코·타이어·배터리·신호 확인) / F1 테마(주행+DPF 한 화면 게이지, 하단 탭바 없음, 오른쪽 위 `설정` 단추로 신호 확인 화면) / 시계 테마(시계·주행·DPF 3탭).
- **저장·전환**: `State.theme`(기본 `analyze`, 모르는 값은 분석으로 폴백). 신호 확인 화면 상단 8번째 `테마` 단추로 분석→F1→시계 순환. 바꾸면 새 테마 첫 화면으로 간다.
- **F1 화면**: RPM 가변 눈금(3000부터 200 단위, 1분 유지 뒤 역순 감소)과 SPEED 가변 눈금(100부터 20 단위), BOOST 그래프(+0.5부터 0.1 단위, 1분 유지 뒤 역순), 차압 그래프(0~60 hPa·60초), 공기량 그래프(60초, 눈금 자동), 배터리 그래프(전압 10~15 V 고정 + 전류 민~맥스, 두 색), GEAR 박스(왼쪽 기어 크게 / 오른쪽 위 락업 / 오른쪽 아래 순간분사량 cc/m), 타일 6개(미션오일·냉각수·흡기온/외기온·공기량·엔진 부하·주행거리/시간+평균연비/소모연료량), 맨 아래 4블록(DPF·차압·타이어 공기압·온도·배터리), 상단 시각·드라이브 모드·시프트 라이트.
- **시계 화면**: 시각 위에 `YYYY년 MM월 DD일 (요일)`, 아래 주행 요약·DPF 요약.
- **검증**: CoreTest **1232 checks, 0 failed**(테마 시험 59개 추가), 로그 재생 **487 checks, 0 failed**, 테마 렌더(`ThemeShot`) **154 checks, 0 failed, 0 layout problems**. 버전 versionCode 33 / versionName 3.4.8, APK SHA-256 `A12A1AC7FCC156872CDE3FD9035227BE06EE1D935D7BAC35357C3A8FF8BE6EA8`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0ze절.

## v3.4.7 정리 요약

- **`turbo`(터보 회전수) 삭제**: 메인 화면에 없고 `0174`가 `41 74 00`(1바이트, 값 없음)만 와서 항목·요청 제거. 항목 52개(CSV 60열), 엔진 그룹 9개.
- **`oil` 정상·sniff 통일**: `22E001`(정상 전용, 응답 0건)과 `015C`(이 차 `00` 고정)를 요청·출처에서 제거하고 두 모드 모두 CAN `0x492` d[4]×0.75−40 °C만 사용. 12-29·30 로그에 `0x492` 값 없음 → 양 모드 빈칸.
- **UI 표시/페이지 분류표**: [`docs/SNIFF_PIDS.md`](docs/SNIFF_PIDS.md)에 `UI 표시`·`페이지` 열 추가. 메인 4개 화면 36개, `신호 확인`만 16개. `oil`·`thr`·`inj`는 메인 화면에 없고 `신호 확인 → 엔진`에만 표시.
- **검증**: CoreTest **1173 checks, 0 failed**(v3.4.7 10개 추가), 로그 재생 **487 checks, 0 failed**(21개 파일). 버전 versionCode 32 / versionName 3.4.7, APK SHA-256 `6C0B496D1921B99C2A115BD324DCC2CFFA1545EE193CC9E03C9DE208AE130216`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zd절.

## v3.4.6 정정 요약

- **22ED05 d[31]**: 지시/마찰 토크 해석 보류. `d[31]−d[30]=11~14 raw`(26~33 Nm)와 냉간 증가는 사실이나, `d[30:32]` BE/LE ×600/255는 최대 32,685/40,485 Nm로 범위 밖이고 ×600/65535는 127.2/157.5 Nm라 16비트 근거가 없음. **토크 관련 신호[추정]**로만 두고 앱은 d[30]만 `ctq`[추정].
- **22ED01 d[19]**: 22ED27 전압과 r=0.94·복제 관계는 유지되나 좁은 전압 범위(11.8~14.7 V)로 회귀 절편이 불안정해 `bv` 예비 출처에서 제거(참고/보조 검증용). `bv`는 22ED27→0142→22B002→0x549.
- **22ED94**: 오프셋 제거 스냅샷으로 정리(`d4=d11−63±1`, `d5=d37−21`, `d6=d38−21`; 63×0.784314≈49.4°C, 21×4.7098≈98.9°C).
- **검증**: CoreTest **1182 checks, 0 failed**(v345에서 bv d19 시험 1개 제거, v346 2개 추가), 로그 재생 **487 checks, 0 failed**(21개 파일). 버전 versionCode 31 / versionName 3.4.6, APK SHA-256 `DCAB5693251A4A485AE4D8CD8C2E89C59B1FFAA7A719A2E895F4543C7D300FAB`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zc절.

## v3.4.5 변경 요약

- **회전수 곱셈(`Src.obdMul`)**: `Src.factor` 항목 id를 `Model.calcOne`에서 곱한다. rpm이 없으면 값 없음. `flow` 대체값은 `Model.frame` 적산 경로를 타서 `used`·`left`·`eco`에도 반영된다.
- **엿듣기 빈칸 보강**: `rail`←`22ED01` d[5]×10.1 bar[추정](`0159` 3쌍 9.98~10.20 bar/bit), `maf`←d[7]×rpm÷5067[추정](16쌍 평균 오차 2.28%), `flow`←d[18]×rpm×5.3537e-5 L/h[추정](정상 15/18쌍 평균 오차 2.27%, 과도기 3쌍 제외). `22ED94` d[4]×0.784314−0.5882 → `cool` 예비, d[5]×4.7098+0.0942 → `cat` 예비, d[6]×4.7098+0.0942 → `egt` 예비[추정].
- **분석만 한 것**: 22ED01 d[6]·d[8] 미확인, 22ED05 d[31] 지시 토크 후보[추정]·d[4]/d[27] 미확인, 22ED94 d[0]/d[2]/d[3] 복제[검증]이나 앱 미반영.
- **검증**: CoreTest **1181 checks, 0 failed**(v345 15개), 로그 재생 **487 checks, 0 failed**(21개 파일). 버전 versionCode 30 / versionName 3.4.5, APK SHA-256 `F51DD3DE0837DF1108C9B061E86ACEC6337C25858656B4E5077758C6E689F660`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0zb절, [`docs/SNIFF_PIDS.md`](docs/SNIFF_PIDS.md).

## v3.4.4 변경 요약

- **엿듣기 값 보강**: 12-30 실차 로그로 `cool` ← `22ED01` d[11]·`22E0F1` d[8] ×0.784314−50 °C [검증: `0105`와 652쌍 평균 오차 1.42°C, 08:47~08:48 raw 113→116 = 38.63→40.98°C], `boost` ← `22ED01` d[25] ×13.72549 hPa − 대기압(d[9]) [검증: 40쌍 평균 오차 0.0088 bar], `egt` ← `22ED03` d[38] ×4.7098+99 °C [추정: OBDb `STINGER_EXH_T_2_UP_DPF`, `0178`과 평균 3.6°C 차], `pedal` ← `22ED01` d[14] ×100/255 [추정: 유휴 37=14.51%로 `0149` 일치]. `22E001` d[34]/1.3333−48 °C 엔진 오일 대체[미확인]를 30초 능동 요청에 추가(로그 응답 0건).
- **공존 실차 확인**: 12-30 08:47:24 초기 무송신 엿보기에서 몬스터게이지 `7E1032201A0` 요청을 감지해 `엿듣기 고정(무송신)`로 전환, 이후 우리 앱 `obd rx`/`probe` 0건.
- **검증**: CoreTest **1166 checks, 0 failed**, 로그 재생 **487 checks, 0 failed**(21개 파일). 버전 versionCode 29 / versionName 3.4.4, APK SHA-256 `85C59681F6DE6CC422C5DE788836A8AB98D5F42AC244AC42E87E55139FB17EED`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0za절, 항목별 정상/sniff 표는 [`docs/SNIFF_PIDS.md`](docs/SNIFF_PIDS.md).

## v3.4.3 변경 요약

- **OBD 공존 무송신 고정**: `SniffGate`를 ACTIVE/CHECK/SNIFF/SILENT 상태로 재작성. 연결 직후 600ms `ATMA` 무송신 엿보기(능동 요청 전, `ATCFC0` 필수) → 다른 진단기 OBD 요청(`Sniffer.requestLine`) 또는 응답 2줄 이상 감지 시 그 연결은 `SNIFF` 고정(능동 재시도 없음). 능동 중에는 초기 3분 4초마다·이후 15초마다 600ms 엿보기로, 시동 후 약 1분 뒤 시작하는 몬스터게이지 OBD 감시를 조기에 감지.
- `Elm.monitorStart`/`monitorStartRaw`는 `ATCFC0` 거부 시 `IOException`으로 ATMA를 시작하지 않음. `ATCFC0`/ATMA 불가 어댑터에서 foreign을 감지하면 `SILENT`(무송신 대기). ATMA가 계속 스스로 멈추면 `SniffRetry`로 재시작/7E8 축소 후 `SILENT`로 남음(능동 복귀 없음).
- **검증**: CoreTest **1158 checks, 0 failed**, 로그 재생 **437 checks, 0 failed**(20개 파일). 버전 versionCode 28 / versionName 3.4.3, APK SHA-256 `071279F485B0AD762DFFF4A4C7619EDF3B4D7862DB76A6F8246CFA60EC775403`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0z절, [`docs/DOUBLE_OBD.md`](docs/DOUBLE_OBD.md).

## v3.4.2 변경 요약

- **촉매 온도 대체 매핑**: 표준 `013C`가 이 차에서 `01 8E`(≈-0.2°C)만 오고 무효라서, `22ED03` d[37] (bix296, 1차)·d[38] (bix304, 2차) × 4.7098 + 99 °C를 `cat` 대체 출처로 추가. `22ED03`은 엿듣기에서도 상대 진단기가 이미 요청하므로 새 요청 없이 sniff에서 표시됨(로그 재생 108°C, d37 108~127°C·d38 108~137°C). `013C`가 유효하면 그대로 우선.
- **검증**: CoreTest **1159 checks, 0 failed**, 로그 재생 **437 checks, 0 failed**. 버전 versionCode 27 / versionName 3.4.2, APK SHA-256 `C053FAB3030F06F18C5A90F425E99A2E2C38A2E5D5D932AF50E0B594BD43DF80`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0y절

## v3.4.1 변경 요약

- **엿듣기 응답 해독**: `2201A0` d[4:6] BE÷4 RPM 대체, `22ED29` d[0:2]×0.15259 mg DPF 황, `22B002` d[5]÷12.8 V 계기전압 대체·d[6:9] BE24 누적거리 대체, `22ED05` d[30]×600/255 Nm 크랭크 토크[추정]를 추가(값 51→53개·CSV 59→61열). `22B004`는 미해석.
- **검증**: CoreTest **1153 checks, 0 failed**, 로그 재생 **437 checks, 0 failed**(20개 파일). 버전 versionCode 26 / versionName 3.4.1, APK SHA-256 `BE050F071EEC635C3BDF5056050FB5FD762CA91D61752931E6DE251B2415B9F2`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0x절

## v3.4 변경 요약

- **시동 중 OBD 미연결 60초 자동 종료(B안)**: `ExitWatch`가 시동 ON + `연결됨…`(엿듣기 포함)이 아닌 상태를 60초 세면 종료. 연결되면 리셋, 끊기면 다시 60초, 시동 OFF/UNKNOWN이면 취소. 설정 화면 예외 없음.
- 종료: 로그·CSV·상태를 io 스레드에서 동기 flush한 뒤 `obd 종료: 시동 중 OBD 연결 없음 60초` 기록 → `stopService(DashService)` → `ACTION_EXIT` 방송으로 `MainActivity.finish()` → 0.8초 뒤 프로세스 종료. `DashService.onStartCommand`는 `START_NOT_STICKY`.
- 검증: CoreTest **1131 checks, 0 failed**, 로그 재생 **248 checks, 0 failed**. 버전 versionCode 25 / versionName 3.4. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0s절
- **부팅 훅 최종 정리(2026-12-29, APK 변경 없음)**: ADB_ON·test 훅·root 프로브·USB OBD helper 제거. 정상 부팅은 USB를 건드리지 않고(`host already ok`), 이전 ADB_ON 잔여 상태만 1회 정리합니다. `stinger_log.sh`와 앱 설치·실행은 유지. SD `ADB_ON` 삭제, 최종 훅 SHA-256 `68A610CE…`. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0w절
- **ADB 직결 진단(2026-12-29)**: MICOM UART `0x88xx` 0건, `0x0723`/`0x8222` 응답 없음, IVI 서비스에 엔진 OBD API 없음. MICOM 02.04.21 표기 정정(`0x15`=21) 및 게이트 분석 유효 확인. 상세는 0v절

## v3.3 변경 요약

- **전체 CAN 엿듣기(ATMA ALL)**: `ATCM000`(마스크 0)을 먼저 보내고, 거절 시 `ATCRA`(인자 없음)/`ATAR`로 필터를 풀고 `ATMA`. 실패 시 7EX→7E8, 버퍼 넘침 잦으면 7E8.
- **CAN 대체 값**: `0x316` data[2..3] LE×0.25 rpm, `0x329` data[1]×0.75−48°C, `0x492` 부스트·data[4]×0.75−40°C 오일. OBD가 살아 있으면 OBD 우선, 2.5초 넘게 오래되면 CAN 대체. 일반 CAN은 같은 ID 25Hz 이하 전달.
- **진단**: `obd raw` OBD+일반 CAN 원문 12000줄/연결, 상한 도달 기록. 7A8/7CE 5초 창 제거(전체 수신에 포함).
- **UI**: OBD 연결/엿듣기 중 "OBD 어댑터 필요" 오탐 제거, `기록 중 · 수신 N/51 · 확인 M/51`, 엿듣기 중 RPM 대기 안내.
- **하루 CSV**: `drive_날짜.csv`·`sig_날짜.csv` 이어 쓰기, 헤더 변경/8MB 시 `_2`, 옛 `_HHMMSS` 파일과 구분.
- 검증: CoreTest **1110 checks, 0 failed**, 로그 재생 **248 checks, 0 failed**. 버전 versionCode 24 / versionName 3.3. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0r절

## v3.2 변경 요약

- **배터리 22ED27**: b6~b8이 이 차에서 0xFF라 b32~b37의 16-bit 블록에서 전압(`/1000+6`), 전류(부호 있는 `/10`), 온도(`/2−40`)를 읽음. 잔량/수명/용량은 기존 자리. 저장 형식 7(손대지 않은 v3.1 기본 설정만 이전)
- **TPMS 22C00B**: ×0.2psi, 뒤 왼쪽=오프셋 16·뒤 오른쪽=12로 순서 수정, 정차 중 빈 응답이면 최근 10분 내 받은 바퀴별 값 유지, 실제 값 첫 응답 원문 추가 기록
- **값 없음 처리**: 015C `00`/`FF`, 013C `01 8E`, 0174 1바이트 응답
- **원문 진단**: 엿듣기 중 7A8·7CE를 5초씩 엿보기, OBD 헤더 원문 `obd raw`(1200줄/연결), `SniffGate.hold`, `22ECD0` probe
- 검증: CoreTest **1076 checks, 0 failed**, 로그 재생 **224 checks, 0 failed**. 버전 versionCode 23 / versionName 3.2. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0q절

## v3.1 변경 요약

- 코어 감사 수정: 폴링 slow 기아·NRC 오탐, ELM 드레인/ATMA 중지, Sniffer 빈 응답/헤더, 재생 stale·연료 보정, AutoShow/IgnWatch/State/UI 경계. 저장 형식 6 그대로. CoreTest 1002 checks. 버전 versionCode 22 / versionName 3.1. 상세는 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 0p절

## v3.0 변경 요약

- **기본 출처**: OBD(블루투스/USB)가 다시 앞, 0x88xx를 거치는 내비 CAN(0x316·0x329·0x492·0x200·0x111·0x112·0x545·0x547·0x549·0x593)은 뒤의 대체. 실차에서 확인한 내비 메시지(0x84xx·0x86xx)는 그대로 앞
- **연비 분리**: `eco`=`시동 후 연비`(앱 계산만), `avg`=`계기판 평균 연비`(0x5D7만). CSV 열도 분리. 소모량을 받지 못한 구간의 거리는 시동 후 연비에서 제외
- **재생 판정**: OBD `22E0F1` DPF 온도 550°C 이상. 0x492 `DpfLampStat`은 직접 골랐을 때만
- **ATMA 재시작 제한**: 30초 못 버티고 끝나면 1초·3초 뒤 재시도, 3번째에 필터 `7E8`, 또 3번이면 그 연결에서는 중단(전체 수신 `ALL` 없음)
- **`안 오는 신호`**: 이 차가 원래 안 보내는 10개는 직접 고른 경우에만 세고 `(이 차에서 원래 안 오는 신호 N개 제외)`로 표시
- **값 대체**: 처음 식의 값이 범위 밖이면 다음 출처로. 0x492 엔진 오일 0은 값 없음. 소모량 신호가 둘 다 오면 화면에 쓰는 쪽만 적산
- 저장 형식 6. 검증: CoreTest **953 checks, 0 failed**, 로그 재생 103 checks. 화면 상태·그림은 [`docs/CHANGELOG.md`](docs/CHANGELOG.md) 6절
- 버전: versionCode 21 / versionName 3.0

## v2.7~v2.9 변경 요약

- **v2.7**: 내비 `0x84FA`(드라이브 모드) 구독·기록, 바이트7 상위 니블을 코드 숫자로 표시(이름 미확정)
- **v2.8**: 엔진 OBD 표준 PID 10개(0104·0111·0149·0159·015C·015D·0162·013C·0178·0174)와 `엔진` 그룹 추가. 실차 응답은 미검증
- **v2.9**: 0x88xx CAN을 기본 출처로 옮김 → v3.0에서 OBD 우선으로 되돌림. 부스트 CAN 후보를 LG식(0x492)으로 정리, 0x492 데이터4=엔진 오일 추가, DPF 잔량의 잘못된 CAN 후보 제거

## v2.6 변경 요약

- **RPM 색**: 오르내림과 상관없이 2200부터 주황, 3000부터 빨강. 오름/내림 색은 1초 유지하고 정속 흔들림에는 켜지지 않음 (`core/RpmTone`)
- **자동 화면**: 켜짐 상태를 저장하지 않고 시동을 켤 때마다 꺼진 상태로 시작 (`core/IgnWatch`)
- **DPF 잔량 빨강**: 15.6 g → 16 g. **부스트**: `010B` 상한 255 kPa도 값으로 표시
- **OBD 연결**: 어댑터가 ATMA를 스스로 끝내면 다시 엿듣기 시작, USB가 빠졌을 때 재확인 간격 1초
- 검증: CoreTest **696 checks, 0 failed**, 로그 재생 103 checks, PC 렌더. **엿듣기 재시작·USB 재확인·시동 감지는 실차 확인 필요**

### v2.5 (이전)

- **자동 화면 시작 조건**: 10초 대기는 설정 페이지에서 자동 화면을 켠 뒤에만. 10초 안에 다른 페이지로 이동하면 그 페이지부터, 10초가 지나면 주행부터 5초 순환. 다른 페이지에서의 전역 10초 유휴 시작은 없음(설정 밖에서 켜져 있으면 바로 순환). 순환 중 페이지 선택 시 즉시 그 페이지로 가고 자동 꺼짐
- **RPM 기준**: 2200 rpm부터 주황, 약 3000 rpm(2980)부터 빨강, 강조 구간 2200~3500 (`UiFx.HOT_AT=.6`)
- **정비 페이지 삭제**: 하단 탭 6개 → 5개(주행·DPF·에코·타이어·배터리·신호 확인), 탭 폭 재배치, 정비 목록·수정·숫자판·탭 경고 제거. 저장 파일의 정비 기록과 `core/Maint.java`는 호환을 위해 유지(화면 미표시)
- PC 시험: CoreTest **656 checks, 0 failed**. PC 렌더로 5탭 배치·연결 화면 5버튼·자동 화면 10초 시작·5초 순환·페이지 선택 시 종료 확인
- 버전: versionCode 16 / versionName 2.5, `Ui.VERSION = "2.5"`

### v2.4 (이전)



- **화면 갱신 4fps**: `DashView.FRAME_MS` 250ms(10fps → 4fps). 막대 부드러움은 실제 경과 시간(dt) 기반 지수 감쇠로 유지(0.1초에 .5/.12이던 속도를 시정수 144ms/786ms로), 오름/내림 판정은 0.1초 기준 환산
- **디젤 기준**: RPM 강조 2500~4000 rpm(빨강 약 3500부터), DPF 잔량 12~18 g(12 g 주황·16 g 빨강·`재생 시도 16g` 기준선·18 g 최대), 냉각수 정상 85~95°C(미만 파랑, 96~104 주황, 105 이상 빨강+테두리)
- **끝 띠·잔상 색**: 고정색이 아니라 막대 색을 따라감 — 끝 띠 = 막대 색을 흰색 쪽 45%, 잔상 = 배경 쪽 55% (`UiFx.mix`)
- **에코 화면(UI 강화)**: 현재 연비 값·테두리 등급 색(1.15배↑ 밝은 초록 / 1배↑ 초록 / 0.5배↑ 주황 / 그 아래 빨강), 최근 2분 막대 4등급 색 + 밝은 위 끝 + 마지막 막대 숨쉬기, 범례 4등급
- **자동 화면**: 설정(`신호 확인 → 연결`)에 `자동 화면 켜기/끄기` 추가(`State.autoShow`). 설정 페이지를 벗어나거나 10초 조작이 없으면 주행→DPF→에코→타이어를 5초마다 순환. 순환 중 페이지를 고르면 그 페이지로 가고 자동 꺼짐. 규칙은 `core/AutoShow`
- PC 시험: CoreTest **659 checks, 0 failed**, `replay.ps1` 103 checks. 실행 화면은 800×425 PC 렌더로 확인(꺼짐 화면은 이전과 같은 색·배치, 4fps의 보간만 시간 기반)
- 버전: versionCode 15 / versionName 2.4, `Ui.VERSION = "2.4"`

### v2.3 (이전)



- 설정(`신호 확인 → 연결`)에 **UI 강화 켜기/끄기** 추가 — 기본 꺼짐(가벼운 화면), `State.uiFx`로 저장, 정차 중에만 누름
- **RPM 오름/내림**: 주행 화면 위 막대가 오르면 주황, 내리면 파랑, 3500 rpm부터 주황·4500 rpm부터 빨강으로 바뀌고 밝은 끝 띠가 움직임·고회전에 따라 굵어지며 숨쉬듯 오르내림. 내려갈 때 옅은 파랑 잔상, RPM 숫자도 같은 색
- **DPF 화면**: 부스트 게이지 0.8 bar부터 주황·약 1.22 bar부터 빨강·음압 파랑, 끝 띠와 잔상. DPF 잔량 막대 15 g부터 주황·24 g부터 빨강과 숨쉬는 끝 띠
- `core/UiFx`: 오름/내림(`trend`), 빠르기(`rate`), 강조 정도(`rpmHeat`/`boostHeat`/`sootHeat`), 숨쉬기(`pulse`) 계산 (Android 비의존)
- PC 시험: CoreTest **589 checks, 0 failed** (UiFx·State.uifx 21개 추가). 꺼짐 상태 그리기는 v2.2와 동일
- 버전: versionCode 14 / versionName 2.3, `Ui.VERSION = "2.3"`

### v2.2 (이전)



- 다른 OBD 진단기 공존: `Elm.parse`가 남의 응답을 무시하고 `Reply.foreign`으로 표시, `Poll`은 7F 2회 연속일 때만 미지원 확정(`never(key)`)
- `Sniffer`: ELM327 `ATMA` 프레임을 헤더별 ISO-TP로 재조립해 `41 PID` / `62 DID` 응답으로 만들어 `Model`에 전달
- `SniffGate`: 남의 응답 감지 → 엿듣기, 다른 OBD 통신 10초 끊기면 능동 요청 1회 재시도, 연속 충돌 시 20→40→60초, 30초 깨끗하면 초기화
- `Elm`: ATMA 읽기/멈추기. 수신 필터 `ATCRA7EX`(ECM·TCU) → `7E8` → `ALL` 순 물러남, `ATCFC0`와 복귀 시 `ATCFC1`·헤더·필터 재설정
- `ObdLink`/`Core`: `foreign` 감지 즉시 능동 폴링 중단 → ATMA 엿듣기 → `onSniff(key, data)` → `Model.frame`. ATMA를 거절하는 어댑터에서는 능동 파싱만 계속
- 상태/로그: `연결됨 · 엿듣는 중(ATMA 7EX)`, `obd ▲ 다른 OBD 응답 감지 → 엿듣기(ATMA)`, `obd sniff <명령> <n>B`, `obd 엿듣기 끝(N개 응답) → 능동 재시도`
- PC 시험: CoreTest **568 checks**, `replay.ps1` 실제 로그 17개 **103 checks, 0 failed**
- 실차 미검증: Vgate iCar Pro 2S에서 `ATCRA7EX` 수용·ATMA 줄 형식·ATMA 종료 후 첫 요청 복귀·Bluetooth 대역폭 ([`docs/DOUBLE_OBD.md`](docs/DOUBLE_OBD.md))
- 버전: versionCode 13 / versionName 2.2, `Ui.VERSION = "2.2"`

### v2.1 (이전)

- USB/CAN ERROR 재연결 백오프(1→2→4→8→15초)와 반복 로그 억제, BUS 시 probe 즉시 중단
- 2018 차량에서 거절(`REFUSED 31`)되는 `22ECD0`·`22E003`·`22E021` probe 제거
- 연료 잔량 필터 강화: 정차 중에도 즉시 반영하지 않고 최근 5표본 중앙값 + 표본당 0.5L 제한, 5분 공백 후 기준 재설정
- 시동 끈 뒤 DTE 0 꼬리값 무효 처리
- 부스트 게이지 눈금 −0.8~+1.6 bar 조정
