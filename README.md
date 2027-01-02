# Kia Stinger 2018 Gen5 내비 프로젝트

## ⚠️ 중요: 내비 단독으로는 엔진/OBD 데이터를 볼 수 없습니다

**2018 스팅어 2.2 디젤(LGE Gen5)은 내비게이션만으로는 기본 차량 상태 메시지만 받습니다: 속도, 시동/엔진 동작 상태, 주행가능거리·누적거리, 변속 레버, 외기온, 드라이브 모드.**

- **RPM, 냉각수, 부스트, 엔진오일, DPF(포집량·온도·차압·재생), TPMS, 배터리 전압/전류/잔량/수명, MAF, 레일 압력, 분사 시점, EGT 등은 내비로 오지 않습니다.**
- 이 값들은 **Bluetooth/USB OBD-II 어댑터(ELM327 등)로만** 얻을 수 있으며, 대시보드 앱도 OBD 어댑터를 기본으로 사용합니다.
- ADB 직결 실측: MICOM→IVI UART에 `0x88xx` 엔진 CAN은 **0건**이고, IVI가 보낸 CAN 데이터 요청 `TMU_ASK_CAN_DATA(0x0723)`·`ASK_CAN_DATA(0x8222)`에도 MICOM이 **응답하지 않습니다**. 자세한 내용은 [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) 0v절.
- MICOM 펌웨어의 `0x88xx` 엔진 CAN 포워더 20개는 `0xfedf2f9a`.bit2 게이트로 막혀 있습니다. 이 게이트를 펌웨어 패치로 열더라도 **RPM·냉각수·부스트·엔진오일·FCO·ATF/기어 등 일부만** 내비로 가능하며, **DPF·TPMS·배터리·MAF·레일압력·EGT 등은 여전히 OBD-II UDS가 필요**합니다.
- G70 등 다른 차종에서 내비로 엔진 값이 보인다면 이는 하드웨어 차이가 아니라 **플랫폼/게이트웨이 펌웨어가 해당 신호를 열어 보내는지의 차이**입니다. 스팅어도 P-CAN이 내비 M09-B 2/9번에 물리 연결돼 있고 MICOM에 포워더가 구현돼 있으나, 현재 펌웨어에서 게이트가 닫혀 있습니다.
- 최종 부팅 훅은 정상 부팅에서 USB를 건드리지 않아 **CarPlay**가 동작하며, **OBD는 Bluetooth 어댑터**를 사용합니다. (USB OBD 권한 helper는 최종 훅에서 제거)

---

2018 Kia Stinger (CK) **표준형 5세대 내비게이션** (`LGE koecn`, Telechips TCC893X, Android 4.2.2 / API 17)를 위한 개인 프로젝트입니다.

- 순정 `upgrade.lgk` (TERJ / AES-128-CTR 컨테이너)의 검증 구조를 분석하고, **SYST 파티션만 최소 수정**한 개조 ROM을 빌드합니다.
- SD 카드 부팅 훅(최종 V2)으로 로그 스크립트를 시작하고 대시보드 앱을 자동 설치/실행합니다(ADB_ON/USB 스위치 기능은 제거됨).
- **대시보드 앱 소스·릴리스·문서는 [`apps/`](apps/)에 있습니다.** ROM/부팅 훅(`rom/`)과 앱(`apps/`)을 분리했습니다.

> ⚠️ Kia / Hyundai / LGE와 무관한 비공식 개인 프로젝트입니다.  
> 이 저장소에는 순정 펌웨어(`upgrade.lgk`), `.ver`, 지도 데이터, 추출된 순정 바이너리, 서명 키, 차량 로그가 **포함되지 않습니다.**

## 스크린샷

v3.0 화면이고, 실제 `Ui.java`를 PC 하니스에서 렌더한 그림입니다(실차 사진 아님, 예시 값). 전체 14장과 화면별 설명은 [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) 6절.

| 주행 | 에코 |
|---|---|
| ![주행](apps/docs/v3.0/01-drive.png) | ![에코](apps/docs/v3.0/04-eco.png) |
| **DPF** | **타이어 · 배터리** |
| ![DPF](apps/docs/v3.0/03-dpf.png) | ![타이어·배터리](apps/docs/v3.0/05-tyre.png) |
| **신호 확인 — 연료** | **신호 확인 — 연결** |
| ![신호 확인 — 연료](apps/docs/v3.0/07-signals-fuel.png) | ![신호 확인 — 연결](apps/docs/v3.0/12-link.png) |

## 저장소 구성

크게 세 폴더입니다. **`apps/`는 앱, `rom/`은 ROM과 부팅 훅, `docs/`는 ROM·ADB 문서**입니다.

```
.
├─ apps/                  대시보드 앱
│  ├─ dashboard.apk       SD카드에 넣는 설치 파일
│  ├─ app/                앱 소스 · 빌드(build.ps1) · 시험(test/, replay.ps1)
│  ├─ sd-card/            주행 기록을 SD카드로 복사하는 스크립트
│  └─ docs/               변경 기록 · 실차 검증 · 다른 OBD 진단기 공존 · v3.0 화면 그림
├─ rom/
│  └─ build/              ROM 빌더(Build-Rom.ps1) · 부팅 스크립트 · SD 부팅 훅
├─ docs/                  ROM 빌드 · ADB · 제약 · 펌웨어 분석 · 스크린샷
├─ INSTALL.md             설치 · 업데이트 · 복구
├─ hud.md                 CarPlay 경로 안내 → 클러스터/HUD 전달 경로
└─ NOTICE.md · LICENSE · SHA256SUMS · VALIDATION.json
```

| 하려는 일 | 볼 곳 |
|---|---|
| 차에 설치하기 | [`INSTALL.md`](INSTALL.md) |
| 순정 ROM 받기 → mod ROM 빌드 → SD 설치 | [`docs/NAV_UPDATER_GUIDE.md`](docs/NAV_UPDATER_GUIDE.md) |
| 앱 기능 보기, 직접 빌드하기 | [`apps/README.md`](apps/README.md) |
| 앱 변경 기록, OBD 요청표 | [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) |
| 실차에서 확인된 것과 남은 것 | [`apps/docs/VEHICLE_TEST.md`](apps/docs/VEHICLE_TEST.md) |
| 주행 기록을 SD카드로 받기 | [`apps/sd-card/README.md`](apps/sd-card/README.md) |
| ROM 만들기 | [`rom/README.md`](rom/README.md), [`docs/BUILD.md`](docs/BUILD.md) |
| ADB (레거시 v1 훅 전용) | [`docs/ADB.md`](docs/ADB.md) |
| 나머지 문서 목록 | [`docs/README.md`](docs/README.md) |

## 핵심 요약

### 1. ROM (SYST-only, V1)
- 수정 파일은 `/system/bin/changebootpart.sh` **1개 (1412 B, 순정과 동일 크기 in-place 교체)**.
  - 부팅 완료 시 `/storage/sdcard1/stinger_hook.sh`를 찾아 백그라운드로 실행
  - 훅이 없으면 순정 host/CarPlay 상태로 복원
  - 순정 자동모드 로직은 그대로 보존
- 그 외 변경: SYST SHA-256 trailer, TER FNV-1a 슬롯(`TER+0x7bd`), `.ver` 2행 CRC32.
- RECO / BOOT / BIMG / SNAP / SSNP / VTTS / MICO, 부팅 이미지/커널/복구/부트로더, 버전/지문은 **순정 그대로**.
- LGK 경로에는 RSA 서명 검증이 없고, FNV-1a(키 없음) + 파티션별 SHA-256 trailer + `.ver` CRC32만 존재합니다. RSA(`/res/keys`)는 별도의 OTA `update.zip` 경로에만 적용됩니다. 자세한 내용은 [`docs/RESEARCH.md`](docs/RESEARCH.md).

### 2. SD 부팅 훅 (최종 V2)
- 최종 V2 훅(2026-12-29)은 `ADB_ON`/USB device ADB 기능과 USB OBD helper가 없다. 평소 부팅은 순정 host/CarPlay 상태를 유지한다.
- 예전 V1 훅이 남긴 `/data/ATSON`·`/data/system/usb_mode.dat`가 있으면 첫 부팅 때 한 번만 정리한다.
- SD의 `stinger_log.sh`가 있으면 시작하고, `dashboard.apk` MD5를 `/data/local/stinger/dashboard.md5`와 비교해 미설치/변경 시에만 `pm install -r` 후 앱을 실행한다.
- 로그: `/data/local/stinger/hook.log`
- 자세한 사용법은 [`INSTALL.md`](INSTALL.md), [`docs/NAV_UPDATER_GUIDE.md`](docs/NAV_UPDATER_GUIDE.md). (`docs/ADB.md`는 v1 훅 역사 기록)

### 3. 대시보드 앱 (apps/)
- Android 4.2.2(API 17)용 네이티브 대시보드 앱 `com.stinger.dashboard`. v3.5.8(versionCode 54) 릴리스 APK 포함(멀티 테마: 분석/F1/시계, HW301 CarPlay HUD·클러스터 TBT 브리지).
- 블루투스 ELM327(classic SPP)과 USB OBDLink EX(FTDI, Android 4.2.2 사용자 공간 USB-시리얼 드라이버)를 직접 읽습니다.
  - USB 권한 창이 없는 이 내비에서 루트 부팅 훅의 `UsbGrant`가 LGE `IUsbManager.getDeviceList(Bundle)`로 권한을 부여했으나, 최종 SD 훅(0w절)에서는 제거했습니다.
- 표시 값 53개: RPM·속도·기어/락업·크랭크 토크(22ED05, [추정·강함])·부스트(`010B` MAP − `0133` 대기압)·MAF(`0110`)·냉각수·미션오일·엔진 오일(CAN `0x492`)·소모량/연비(시동 후 연비·계기판 평균 연비 분리)·DPF 잔량/황(22ED29)/온도/차압/재생 판정·TPMS 4바퀴·배터리·외기온·연료온도(22ED01 d[27], [추정])·드라이브 모드·엔진 그룹 9개 등(v3.4.7에서 turbo 삭제).
- 주행/신호 로그 기록과 SD 자동 복사, 스팅어 엠블럼 플로팅 진입점 포함.
- 다른 OBD 진단기 공존: 응답에 남의 프레임이 섞이면 능동 요청을 멈추고 ATMA로 엿듣습니다. v3.3은 전체 CAN(ATMA ALL, ATCM000 마스크 0)을 받아 0x316 RPM·0x329 냉각수·0x492 부스트/오일을 읽고 `obd raw`를 기록합니다. v3.4.3부터 연결 직후·주기 600ms 무송신 엿보기(`ATCFC0` 필수)로 상대 요청을 감지하면 그 연결은 SNIFF 고정(능동 재시도 없음, 불가 시 SILENT 무송신 대기)이고, 12-30 실차에서 몬스터게이지 요청 감지→고정·우리 송신 0건을 확인했습니다. v3.4.4는 엿듣기 중 냉각수(`22ED01` d11·`22E0F1` d8)·부스트(`22ED01` d25)·배기가스 온도(`22ED03` d38, 근사)·페달(`22ED01` d14, 추정)을 채웁니다. 상세·항목별 표는 [`apps/docs/DOUBLE_OBD.md`](apps/docs/DOUBLE_OBD.md), [`apps/docs/SNIFF_PIDS.md`](apps/docs/SNIFF_PIDS.md).
- UI 강화(v2.3~v3.0): `신호 확인 → 연결`에서 켜면 RPM 오름/내림·고회전과 부스트·DPF 잔량 바·숫자, 에코 화면이 수치에 따라 색·끝 띠·잔상으로 강조됩니다(기본 꺼짐, 설정 저장). 디젤 기준(RPM 2200부터 주황·3000부터 빨강, DPF 잔량 16 g부터 빨강, 냉각수 85~95°C 정상).
- 자동 화면(v2.4~v3.0): 설정에서 켜고 10초 안에 다른 페이지로 이동하거나 10초가 지나면 주행→DPF→에코→타이어를 5초마다 순환합니다. 순환 중 페이지를 고르면 그 페이지로 가고 자동 화면이 꺼집니다. 시동을 켤 때마다 꺼진 상태로 시작합니다. 화면 갱신은 4fps, 하단 탭은 5개(정비 페이지 삭제).
- v3.0: 기본 출처는 OBD(0x88xx CAN은 대체), `시동 후 연비`와 `계기판 평균 연비` 분리, 소모량 끊긴 구간 거리 제외, 재생 판정은 OBD `22E0F1` 550°C, `안 오는 신호` 구분, 저장 형식 6.
- v3.1: 코어 감사 수정(폴링 slow 기아·NRC 오탐, ELM/ATMA, Sniffer, Model, State/UI) — CoreTest 1002 checks.
- v3.2: 22ED27 b32~b37 배터리(전압·전류·온도), 22C00B TPMS ×0.2·뒤 두 바퀴 순서·정차 중 마지막 값 유지, 015C/013C/0174 값 없음, `obd raw`·7A8/7CE 엿보기·22ECD0 probe, 저장 형식 7 — CoreTest 1076 checks, 로그 재생 224 checks.
- v3.3: ATMA ALL 전체 CAN 엿듣기와 0x316 RPM·0x329 냉각수·0x492 부스트/오일 대체, OBD 연결 중 어댑터 필요 오탐 제거, `수신 N/51 · 확인 M/51`, 하루 한 파일 CSV 이어쓰기(헤더 변경 시 `_2`) — CoreTest 1110 checks, 로그 재생 248 checks.
- v3.4: 시동 중 Bluetooth/USB OBD 미연결이 60초 연속이면 앱 종료(연결 리셋, 끊김 60초, 시동 OFF 취소), `DashService` `START_NOT_STICKY` — CoreTest 1131 checks, 로그 재생 248 checks.
- v3.4.1: 엿듣기 응답 해독 — `2201A0` d[4:6]÷4 RPM 대체, `22ED29` DPF 황, `22B002` 계기전압·누적거리 대체, `22ED05` 크랭크 토크[추정] — 값 51→53개·CSV 59→61열, `22B004` 미해석 — CoreTest 1153 checks, 로그 재생 437 checks(20개 파일).
- v3.4.2: 촉매 온도(`013C`가 `01 8E`로 무효) 대체로 `22ED03` d[37]/d[38] ×4.7098+99 °C 매핑 — sniff 중에도 이미 들어오는 22ED03으로 표시(108~137°C) — CoreTest 1159 checks, 로그 재생 437 checks.
- v3.4.3: OBD 공존 — 연결 직후 600ms·주기 무송신 엿보기(`ATCFC0` 필수)로 다른 진단기 요청 감지 시 그 연결은 엿듣기 고정(능동 재시도 없음), 불가 시 무송신 대기 — CoreTest 1158 checks, 로그 재생 437 checks(20개 파일).
- v3.4.4: 엿듣기 냉각수(`22ED01` d11·`22E0F1` d8, `0105` 대비 652쌍 평균 오차 1.4°C)·부스트(`22ED01` d25 MAP−대기압, 40쌍 평균 오차 0.009 bar)·페달(`22ED01` d14, 추정)·배기가스 온도(`22ED03` d38, 근사) 해독, `22E001` 엔진 오일 30초 요청(실차 미확인) — CoreTest 1166 checks, 로그 재생 487 checks(21개 파일), 항목별 정상/sniff 표 `apps/docs/SNIFF_PIDS.md`.
- v3.4.5: 엿듣기 빈칸 보강 — `rail`(`22ED01` d5×10.1 bar)·`maf`(d7×rpm÷5067)·`flow`(d18×rpm×5.3537e-5 → `used`·`eco`) [추정], `22ED94` d4/d5/d6을 `cool`/`cat`/`egt` 예비로 추가, `Src.obdMul` rpm 곱셈 — CoreTest 1181 checks, 로그 재생 487 checks(21개 파일), 분석은 `apps/docs/SNIFF_PIDS.md`.
- v3.4.6: 검토 반영 정정 — 22ED05 d[31] 지시 토크 확정 보류(토크 관련 신호[추정]), 22ED01 d[19] bv 예비 제거(참고용), 22ED94 오프셋 제거 스냅샷 정리 — CoreTest 1182 checks, 로그 재생 487 checks(21개 파일).
- v3.4.7: 정리 — `turbo` 항목·`0174` 요청 삭제(52개·CSV 60열), `oil` 정상·sniff 모두 CAN `0x492`만 사용(`015C`·`22E001` 제거), `docs/SNIFF_PIDS.md` 표에 `UI 표시`·`페이지` 열 추가(메인 36·신호 확인만 16) — CoreTest 1173 checks, 로그 재생 487 checks(21개 파일).
- v3.4.8: 멀티 테마 — 분석(기존 5탭)/F1(주행+DPF 한 화면 게이지, 설정 버튼)/시계(시계·주행·DPF) 3테마, `State.theme` 저장, 신호 확인 `테마` 버튼, F1 가변 눈금(RPM 3000·200, SPEED 100·20, BOOST 0.5·0.1, 1분 갱신·역순 감소), 부스트·차압·배터리·공기량 그래프, GEAR/락업/순간분사량, 주행정보+평균연비·소모연료량, 시계 날짜·요일 — CoreTest 1229 checks, 로그 재생 487 checks, ThemeShot 렌더 133 checks.
- v3.4.9: 12-30 오후 실차 로그 반영 — 연료 잔량 시간 기준 0.5L/분 제한(엿듣기 출렁임), 부스트 게이지 −0.8~+2.0 bar, F1 차압 60~300 hPa 가변, ATMA 6회 중단 후 60초 재시도(무송신), `ctq` 최대 437.647 Nm([추정·강함]), TPMS 실제 값 확인 — CoreTest 1241 checks, 로그 재생 487 checks(21개 파일), ThemeShot 154 checks.
- v3.4.10: 저녁 로그 재점검 — v3.4.9 연료 필터 검증(0.5L 이상 변동 0회), `22ED05` d[22] 기어 단수[검증], `obd raw` 12000줄 상한 뒤 완성 응답을 `obd msg`로 key별 1초 1개·최대 30000줄 기록 — CoreTest 1241 checks, 로그 재생 487 checks, ThemeShot 154 checks.
- v3.4.11: 상세 로그(`obd raw`/`obd msg`) 연결당 10분 제한 — SD 부하 실측(주행 CSV 50분≈0.4MB, sig≈5.9MB/일, 여유 19.6GB) 후 상세 기록만 제한. CoreTest 1241·로그 재생 487·ThemeShot 154 checks.
- v3.4.12~v3.5.2: **HW301 CarPlay 경로 안내 HUD** — UDP 38888 `STG1` iAP2 Route Guidance를 파싱해 HUD 오버레이로 표시하고 클러스터 TBT(`0x4d1`/`0x4e0`/`0x4d0`) 브리지로 전달. HUD 거리 단위(`km/mi/m/yd/ft`) 보완, 노래 위젯 제거(파서·`hud.log`만 유지), SD `stinger_log.sh`가 `hud.log` 복사, F1 드라이브 모드 매핑 수정(0=COMFORT, 1=SPORT, 2=ECO, 3=SPORT+, 4=CUSTOM, 5=SMART, 6=N MODE, 7=SNOW, 8=ECO+). CoreTest 1506·로그 재생 487·ThemeShot 215 checks.
- v3.5.3~v3.5.7: F1 연료온도 타일(항목 53개·CSV 61열)·GEAR 박스 2×2(부하량·마력·순간분사량·순간 토크)·DPF/주행정보 카드 통일·퓨얼컷 표시·타이어 카드 평균/편차, 클러스터 TBT(`ClusterTbt`: 거리 문자열 파싱·방향각 코드·접근 바 레벨 0~10, 로딩 숨김·2초 디바운스). CoreTest 1558·로그 재생 511(22개 파일)·ThemeShot 224 checks.
- v3.5.6~v3.5.8: HUD 목적지명 미전송(`F4 00 00` 클리어)·목적지 있을 때만 표시·목적지별 닫기 기억·한 번 탭 카플레이 복귀(`REORDER_TASKS`), 다이노 37 RPM 밴드(1000~4000 100 rpm·4000 초과 250 rpm 6칸)×4 부하 밴드=148셀(CSV 148줄, 저·중 hit≥3/고·최고 hit≥1·필터 면제, 4250 이상 있을 때만 축 확장), 3분 추이 3단(속도+1분 평균연비/이벤트 띠/RPM+토크·부스트). CoreTest 1581·로그 재생 511(22개 파일)·ThemeShot 229 checks.
- 부팅 훅 최종 정리(APK 변경 없음): ADB_ON 기능·test 훅·root 프로브·USB OBD helper 제거. 정상 부팅은 USB를 건드리지 않고(`host already ok`), 이전 ADB_ON 잔여 상태만 부팅 초기에 1회 정리합니다. `stinger_log.sh`와 앱 설치·실행은 유지. SD `ADB_ON` 삭제, 최종 훅 SHA-256 `68A610CE…`.
- ADB 직결 진단(2026-12-29): 내비 MICOM UART에서 `0x88xx` 없음, `TMU_ASK_CAN_DATA(0x0723)`·`ASK_CAN_DATA(0x8222)` 무응답, IVI 서비스에 엔진 OBD 경로 없음. 실차 MICOM 02.04.21(버전 바이트 `02 04 15`의 `0x15`=21) 표기 정정, 게이트 분석은 실차 02.04.21 기준 유효.
- 자세한 기능·요청 타임테이블·빌드/설치·실차 검증·화면 상태는 [`apps/README.md`](apps/README.md), [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) 6절, [`apps/docs/VEHICLE_TEST.md`](apps/docs/VEHICLE_TEST.md).

### 4. 현재 검증 상태
- ROM V1: PC 왕복 복호화/재언팩 검증 완료, **실차 플래시 및 부팅 성공**  
  (차량 `/system/bin/changebootpart.sh` 해시가 빌드본과 일치 확인)
- SD 훅 v2 앱 설치·실행 확인 (v1 ADB 연결은 역사 기록)
- 앱 v2.1: USB OBDLink EX 권한·연결·장시간 주행 로그 검증(`apps/docs/VEHICLE_TEST.md`), 재연결 백오프·연료 필터·DTE 꼬리값·부스트 눈금 조정
- 앱 v2.2: 다른 OBD 진단기 공존(응답 혼입 파서 보강·ATMA 엿듣기·10초 백오프) — PC 시험 완료(CoreTest 568 checks, 로그 재생 103 checks), 실차 ATMA 동작은 다음 주행에서 확인 필요
- 앱 v2.3: UI 강화 효과(설정에서 켜기/끄기, RPM·부스트·DPF 바와 숫자 강조) — CoreTest 589 checks, PC 렌더 확인, 실차 화면 확인 필요
- 앱 v2.4: 4fps 갱신·디젤 기준 강조·에코 강조·자동 화면 — CoreTest 659 checks, PC 렌더 확인, 실차 확인 필요
- 앱 v2.5: 자동 화면 시작 조건(설정 10초·이탈)·RPM 2200~3500 기준·정비 페이지 삭제 — CoreTest 656 checks, PC 렌더 확인, 실차 확인 필요
- 앱 v2.6: RPM 색 기준·1초 유지, 시동마다 자동 화면 꺼짐, 엿듣기 재시작 — CoreTest 696 checks, 로그 재생 103 checks, PC 렌더 확인, 실차 확인 필요
- 앱 v2.7: 드라이브 모드 `0x84FA` 수신(코드 숫자) — CoreTest 700 checks, 코드↔이름 미확정
- 앱 v2.8: 엔진 표준 PID 10개·`엔진` 그룹 — CoreTest 760 checks, 실차 응답 미검증
- 앱 v2.9: 0x88xx CAN 기본 출처 실험(0x5D7 평균 연비 이름 변경) — CoreTest 788 checks, 실차 로그에서 0x5D7 평균 자리 0 확인
- 앱 v3.0: OBD 우선 복원·연비 항목 분리·끊김 구간 제외·22E0F1 재생 판정·ATMA 재시작 제한 — CoreTest 953 checks, 로그 재생 103 checks, 화면 상태 그림 14장; ATMA·550°C 재생은 실차 확인 필요
- 앱 v3.1: 코어 감사 수정 — CoreTest 1002 checks, 로그 재생 103 checks
- 앱 v3.2: 22ED27 배터리 블록(전압·전류·온도)·TPMS 순서/×0.2/정차 중 마지막 값·015C/013C/0174 값 없음·`obd raw`/7A8·7CE 엿보기/22ECD0 probe — CoreTest 1076 checks, 로그 재생 224 checks; 22C00B 실제 값 원문·7A8/7CE 엿보기는 다음 주행에서 확인
- 앱 v3.3: ATMA ALL 전체 CAN·0x316 RPM/0x329 냉각수/0x492 부스트·오일, 오탐 제거, `수신/확인` 카운터, 하루 CSV 이어쓰기 — CoreTest 1110 checks, 로그 재생 248 checks; ATMA ALL·0x316 실차 원문은 다음 주행에서 확인
- 앱 v3.4: 시동 중 OBD 미연결 60초 자동 종료(B안), 종료 시 저장·서비스/액티비티/프로세스 종료 — CoreTest 1131 checks, 로그 재생 248 checks; 실차 동작 확인 필요
- 앱 v3.4.1: 엿듣기 2201A0 RPM·22ED29 DPF 황·22B002 계기전압/누적거리·22ED05 크랭크 토크[추정] 해독 — CoreTest 1153 checks, 로그 재생 437 checks(20개 파일); 22ED05 스케일·주행 중 2201A0 대조는 추가 실차 확인 필요
- 앱 v3.4.2: 촉매 온도 22ED03 d[37]/d[38] 대체 매핑, sniff·능동 모드 표시 — CoreTest 1159 checks, 로그 재생 437 checks; d37/d38 센서 의미·실차 온도 일치는 추가 확인 필요
- 앱 v3.4.3: OBD 공존 무송신 고정(초기·주기 엿보기, ATCFC0 필수, 재시도 제거) — CoreTest 1158 checks, 로그 재생 437 checks; 12-30 실차에서 초기 엿보기 감지→SNIFF 고정·우리 송신 0건 확인
- 앱 v3.4.4: 엿듣기 냉각수·부스트·페달·배기가스 온도 해독, 22E001 엔진 오일 30초 요청 — CoreTest 1166 checks, 로그 재생 487 checks(21개 파일); 22E001 응답·고부하 페달·d38 EGT 위치는 추가 실차 확인 필요
- 앱 v3.4.5: `rail`/`maf`/`flow`/`bv` 엿듣기 대체와 `22ED94` cool/cat/egt 예비 추가 — CoreTest 1181 checks, 로그 재생 487 checks(21개 파일); 고부하 MAF/flow/rail 정확도와 d[6]·d[8] 의미는 추가 실차 확인 필요
- 앱 v3.4.6: d[19] bv 제거·22ED05 d[31] 해석 보류·22ED94 구조 정리 — CoreTest 1182 checks, 로그 재생 487 checks(21개 파일); 고부하 MAF/flow/rail 정확도와 d[6]·d[8] 의미는 추가 실차 확인 필요
- 앱 v3.4.7: turbo 삭제·oil 정상/sniff 통일(CAN 0x492)·UI 페이지 분류표 — CoreTest 1173 checks, 로그 재생 487 checks(21개 파일); 고부하 MAF/flow/rail 정확도와 d[6]·d[8] 의미는 추가 실차 확인 필요
- 앱 v3.4.8: 멀티 테마(분석/F1/시계)·F1 게이지 화면·하단 4블록·그래프 4종 — CoreTest 1229 checks, 로그 재생 487 checks, ThemeShot 133 checks; 실차에서 F1 화면의 그래프·눈금 동작 확인 필요
- 앱 v3.4.9: 연료 출렁임 수정·부스트 +2.0 bar·F1 차압 가변 눈금·ATMA 60초 재시도 — CoreTest 1241 checks, 로그 재생 487 checks, ThemeShot 154 checks; 고부하 MAF d[7]=255 포화와 d[6]·d[8] 의미는 추가 확인 필요
- 앱 v3.4.10: 저녁 로그 재점검·`22ED05` d22 기어[검증]·원문 상한 뒤 `obd msg` 요약 — CoreTest 1241 checks, 로그 재생 487 checks, ThemeShot 154 checks
- 앱 v3.4.11: 상세 로그 10분 제한(주행 CSV·이벤트·sniff 고정 유지) — CoreTest 1241 checks, 로그 재생 487 checks, ThemeShot 154 checks
- 앱 v3.5.2: HW301 CarPlay HUD·클러스터 TBT 브리지·HUD 거리 단위 보완·F1 드라이브 모드 매핑 수정 — CoreTest 1506 checks, 로그 재생 487 checks, ThemeShot 215 checks; HUD 실차·클러스터 코드 매핑은 추가 확인 필요
- 앱 v3.5.3~v3.5.7: F1 연료온도 타일·GEAR 2×2·카드 통일·퓨얼컷·타이어 카드, `ClusterTbt` 거리/방향/접근 바 보정 — CoreTest 1558 checks, 로그 재생 511 checks(22개 파일), ThemeShot 224 checks; 클러스터 TBT 보정은 01-01 실차 hud.log 확인분, F1 표시는 ThemeShot 렌더 확인
- 앱 v3.5.6~v3.5.8: HUD 목적지/닫기 조건·한 번 탭 카플레이 복귀, 다이노 37×4(148셀)·3분 추이 3단 개편 — CoreTest 1581 checks, 로그 재생 511 checks(22개 파일), ThemeShot 229 checks; HUD·추이 표시는 PC 시험 기준
- 부팅 훅: ADB_ON/test/root probe 제거, 정상 부팅은 USB를 건드리지 않음(`host already ok`), 이전 ADB_ON 잔여 상태만 1회 정리 — 12-30 최종 훅 실행(`host already ok`)·v3.4.4 설치/실행 확인
- ADB 직결 진단: MICOM UART `0x88xx` 0건, `0x0723`/`0x8222` 무응답, IVI 서비스 엔진 OBD API 없음; MICOM 02.04.21 표기 정정
- 상세 수치: [`VALIDATION.json`](VALIDATION.json), [`rom/build/MANIFEST_V1.json`](rom/build/MANIFEST_V1.json)

## 호환성

- 대상: **2018 Kia Stinger (CK) 표준형 5세대 내비** (`CK.KOR.SOP.061.250114.STD_M`, LGE `koecn`, TCC893X, Android 4.2.2)
- 다른 차종/연식/내비(해외형, 4세대, 순정 옵션 차이 등)에는 사용하지 마세요.
- `upgrade.lgk`와 `.ver`는 저장소에 없으므로, 사용자가 직접 정식 경로로 받은 순정 패키지로 빌드해야 합니다.

## 설치

[`INSTALL.md`](INSTALL.md)를 참고하세요.

1. 순정 `upgrade.lgk` / `.ver` 백업
2. `rom/build/Build-Rom.ps1`로 개조 ROM 빌드 및 PC 검증
3. SD 카드(루트)에 빌드한 `upgrade.lgk`, `Stinger_Navigation.ver`, `stinger_hook.sh`, [`apps/dashboard.apk`](apps/dashboard.apk) 배치
4. 차량 업데이트 메뉴에서 업데이트 실행 (동일 버전 경고 시 재설치 허용)
5. 부팅 후 SD 훅이 로그 스크립트 시작, 앱 설치/실행 (USB/ADB 스위치 없음)

## 개발 · 빌드

**일반 사용자(Windows):** PowerShell 5.1과 본인 순정 `upgrade.lgk` + `Stinger_Navigation.ver`만 있으면 됩니다.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\rom\build\Build-Rom.ps1 `
  -StockLgk "D:\stock\upgrade.lgk" -StockVer "D:\stock\Stinger_Navigation.ver" -OutDir ".\Stinger_SD_build"
```

- 입력 순정 펌웨어(크기/SHA-256/`.ver`)를 검증하고, 내부에서 복호화·해시 계산 후 개조 ROM을 생성합니다.
- 기본 설정으로 테스트된 V1 ROM과 **바이트 단위 동일**하게 재현됩니다.
- 빌드/검증 절차: [`docs/BUILD.md`](docs/BUILD.md), [`docs/BUILD_PLAN.md`](docs/BUILD_PLAN.md)
- 정적 분석 보고서: [`docs/RESEARCH.md`](docs/RESEARCH.md)
- 빌드 스크립트: [`rom/build/`](rom/build/)

**대시보드 앱 빌드:** JDK 21과 `android-tools/`를 저장소 루트에 준비한 뒤
`powershell -NoProfile -ExecutionPolicy Bypass -File .\apps\app\build.ps1` → `apps/dashboard.apk` 생성.
자세한 내용은 [`apps/README.md`](apps/README.md).

## 안전 및 면책

- 개조 ROM 플래시는 **본인 책임**입니다. 반드시 순정 ROM을 백업하고, 시동/전원이 안정된 상태에서 SD를 분리하지 말고 진행하세요.
- 소프트웨어/하드웨어 변경으로 인한 손상, 데이터 손실, 보증 상실 등에 대해 작성자는 책임지지 않습니다.
- 자세한 제약은 [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md).

## 참고 프로젝트

전체적인 저장소 구성과 문서 스타일은 아래 MIT 라이선스 프로젝트들을 참고했습니다. (각 프로젝트의 코드/저작물은 해당 라이선스를 따릅니다.)

- [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) — Veloster N JSN 헤드유닛용 대시보드/앱 런처 (MIT)
- [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard) — i30 PD 대시보드 (MIT)

자세한 고지는 [`NOTICE.md`](NOTICE.md)를 참고하세요.

## 라이선스

이 저장소의 개인 작성 코드와 문서는 [MIT License](LICENSE)를 따릅니다.
