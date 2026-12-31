# 주행 기록을 SD카드로 옮기기

앱은 SD카드에 직접 쓸 수 없어서, 부팅할 때 관리자 권한으로 도는 스크립트가 대신 옮깁니다.
`changebootpart.sh`에 부팅 훅이 들어 있는 ROM(Stinger_SD_build_V1)이 필요합니다. 전체 설치 순서는 [`../../docs/NAV_UPDATER_GUIDE.md`](../../docs/NAV_UPDATER_GUIDE.md)를 보세요.

## 넣는 법

아래 3개를 SD카드 맨 위 폴더(지도 `DATA` 폴더가 있는 곳)에 복사하고 내비를 다시 켭니다.

| 파일 | 하는 일 |
|---|---|
| `stinger_hook.sh` | 부팅할 때 도는 최종 V2 스크립트. SD의 `stinger_log.sh`를 시작하고, `dashboard.apk`의 MD5를 비교해 새 버전/미설치일 때만 설치한 뒤 앱을 실행합니다. 로그는 `hook.log`. ADB_ON/USB OBD 도우미는 없습니다 |
| `stinger_log.sh` | 기록을 SD카드로 옮깁니다. 주행 기록·신호 로그(`sig_*.csv`)를 2분마다 늘어난 부분만 복사합니다 |
| `LOG_COPY` | 빈 파일. 이 파일이 있을 때만 옮깁니다. 지우면 멈춥니다 |

이미 다른 `stinger_hook.sh`를 쓰고 있으면 바꾸지 말고, 그 파일의 `SD=/storage/sdcard1` 아래에 이 줄만 넣습니다.

```sh
if [ -f $SD/stinger_log.sh ]; then /system/bin/sh $SD/stinger_log.sh & fi
```

줄바꿈은 LF여야 합니다. 윈도우 메모장에서 고치지 마세요.

## 쌓이는 곳

- `StingerDash/2026-12/drive_날짜_시각.csv`: 주행 기록. 달마다 폴더가 나뉘고, 5분 넘게 쉬면 새 파일이 됩니다
- `StingerDash/log/`: 신호 원본(`sig_*.csv`), 오류 기록, 스크립트 기록(`hook.log`, `copy.log`). `usb_grant.log`는 예전 V1 훅 시절 파일로만 남을 수 있습니다.
  `sig_*.csv`는 매 회차 늘어난 부분을 복사하고, `hook.log`와 `copy.log`는 부팅 뒤 첫 회차에 복사합니다

## SD카드 보호

- 새 기록이 있을 때만 2분에 한 번, 늘어난 부분만 씁니다
- 쓰는 순간에만 쓰기 가능으로 바꾸고 바로 읽기 전용으로 되돌립니다
- 남은 자리가 1GB보다 적으면 쓰지 않습니다
- 지도 파일은 건드리지 않습니다

## 앱 변경 기록

- 2026-12-28 v1.4: OBD 어댑터(블루투스 ELM327 및 USB OBDLink EX/FTDI 등) 연결 화면과 직접 읽기 기능을 추가했습니다.
  이 내비에는 PIN 입력창이 없어 앱이 PIN(1234→0000)을 자동 입력하고, USB 권한 창도 동작하지 않아 root 부팅 훅이 `UsbGrant` 보조 프로세스로 권한을 부여하려고 시도합니다(2026-12-28 로그에서는 아직 USB 연결 성공 미확인).
  DPF 값이 없을 때는 플로팅 창 대신 스팅어 아이콘을 띄우고, 값이 오면 기존 DPF 창으로 바뀝니다.
  연결 화면은 신호 확인 → 연결 → OBD 어댑터이며, 페어링된 기기와 주변 검색 기기를 이름·MAC으로 보여주고 고른 기기의 MAC을 저장합니다.
  OBD 요청표(서비스 01/22)와 값 환산, CAN/앱 계산 값 대체 처리, 예전 설정 이전(format 3), 주행 기록 CSV 열 41개 값(전체 49열),
  `BLUETOOTH`/`BLUETOOTH_ADMIN` 권한, versionCode 5(1.4) 변경이 들어 있습니다.
- 같은 버전에서 연결 페이지에 SD카드 복사 상태 표시(`SD 기록됨 HH:mm` / `새 기록 대기` / `복사 파일 없음`)를 추가했습니다. 이 화면은 SD카드를 읽기만 해서 판단합니다.
- 2026-12-28 v1.5 (versionCode 6): 실차 로그에서 나온 문제를 고쳤습니다. 배터리 `22ED27`의 0xFF 전압·전류·온도 숨김(전압은 `0142` 대체), TPMS 값이 아직 없을 때 `연결 중` 표시,
  DPF 잔량·DPF 온도 요청 30초, 연료 잔량 요청 60초와 주행 중 중앙값·변화 제한, DPF 차압 음수 0 보정, 재생 여부 깜빡임 제거,
  지원 PID 비트맵·명령별 첫 응답 원문(`obd rx …`)·USB 장치 목록 로그 추가, 블루투스 PIN 첫 시도 1234·시동 후 5초 대기, `UsbGrant`/`usb_grant_loop` 로그 추가.
  `stinger_log.sh`는 매 회차 `sig_*.csv`도 복사하고 첫 회차에 `usb_grant.log`를 복사합니다. `stinger_hook.sh`의 `usb_grant_loop`는 로그를 남기고 환경 변수를 명시합니다.
  자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0절에 적었습니다.
- 2026-12-28 v1.6 (versionCode 7): 2차 주행 로그에서 USB 권한 도우미가 `getDeviceList []`를 못 찾는 문제(`NoSuchMethodException`)를 확인해 LGE `getDeviceList(Bundle)`을 쓰도록 수정했습니다.
  EGR 항목(`egr/cmd/egerr`)·요청(`0169/012C/012D`)·화면 패널을 삭제했고(값 38개, CSV 46열), DPF 온도·차압(`22E0F1`)은 1초 우선 폴링(마지노선 2초)으로 바꿨습니다.
  `Poll` 순번·우선순위 스케줄러를 고쳐 부스트(010B) 순번 밀림과 느린 값 지연을 수정했고, 요청 사이 `sleep(150)`을 20ms로 줄였습니다.
  자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0b절에 적었습니다.
- 2026-12-28 v1.7 (versionCode 8): 부스트를 표준 `010B`(MAP) − `0133`(대기압)로 계산하도록 대기압 기본 출처를 `0133`으로 바꾸고(저장 형식 4), `0110` 공기량(MAF, g/s) 항목을 추가했습니다.
  OBDb/Kia-Stinger(CC BY-SA 4.0) 정의를 확인해 `22E003`(목표·실제 부스트 업스트림)과 `22E021`(ECU 터보 부스트·VGT/웨이스트게이트 듀티)은 연결 때 원문만 `obd probe`로 기록하도록 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0c절에 적었습니다.
- 2026-12-28 v1.8 (versionCode 9): MAF(`0110`)와 DPF 온도·차압(`22E0F1`)을 빠른 요청 순환으로 옮겼습니다(둘 다 약 1.1초 갱신). DPF 온도와 차압은 같은 응답이라 차압만 빠르게 하고 온도를 늦출 수 없어 함께 빠르게 갱신합니다.
  요청 사이 쉬는 시간을 10ms로 줄이고, 빠른 요청에서 오는 느린 항목은 60초까지 유지하도록 했습니다. 자세한 타임테이블은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0d절에 있습니다.
- 2026-12-28 v1.9~v2.0 (versionCode 11): 미션(2201A0)을 느린 요청 3초로 옮기고, DPF 잔량 60초·재생 후 주행 2분·대기압 60초·냉각수 10초·TPMS 30초로 늦췄습니다.
  빠른 순환은 RPM·MAP·MAF·연료소모율·DPF 차압/온도(22E0F1) 5개로 약 0.7~0.9초 갱신입니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0e절에 있습니다.
- 2026-12-28 v2.1 (versionCode 12): USB/CAN ERROR 재연결 백오프와 로그 억제, 2018에서 거절되는 확장 DID probe(`22ECD0/22E003/22E021`) 제거,
  연료 잔량 필터 강화(정차 중에도 중앙값·표본당 0.5L 제한, 5분 공백 후 기준 재설정), DTE 0 꼬리값 제거, 부스트 게이지 눈금 −0.8~+1.6 bar 조정.
  자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0f절에 있습니다.
- 2026-12-28 v2.2 (versionCode 13): 다른 OBD 진단기 응답이 섞이면 능동 요청을 멈추고 ELM327 ATMA로 엿들어(`ATCRA7EX` 필터) 같은 항목 값을 갱신,
  다른 OBD 통신이 10초 끊기면 능동 요청 1회 재시도(연속 충돌 시 20→40→60초). 응답 혼입 파서 보강·로그 재생 시험(`replay.ps1`) 추가.
  ATMA 동작은 실차 검증 전이며, 자세한 내용은 [`../DOUBLE_OBD.md`](../docs/DOUBLE_OBD.md)와 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0g절에 있습니다.
- 2026-12-28 v2.3 (versionCode 14): 설정(`신호 확인 → 연결`)에 `UI 강화` 켜기/끄기 추가(기본 꺼짐). 켜면 RPM 오름/내림·고회전, 부스트·DPF 잔량 바와 숫자가 수치에 따라 색·끝 띠·잔상으로 강조됩니다.
  자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0h절에 있습니다.
- 2026-12-28 v2.4 (versionCode 15): 화면 갱신 4fps, 디젤 기준 강조(RPM 2500~4000·DPF 12~18 g·재생 시도 16 g 선·냉각수 85~95°C 정상), 끝 띠·잔상이 막대 색을 따라가고 에코 화면도 UI 강화 시 등급 색으로 다채롭게.
  설정(`신호 확인 → 연결`)에 자동 화면 추가(설정을 나가거나 10초 뒤 주행→DPF→에코→타이어 5초 순환, 페이지 선택 시 즉시 꺼짐). 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0i절.
- 2026-12-28 v2.5 (versionCode 16): 자동 화면 10초 대기는 설정 페이지에서 켠 뒤에만(10초 안에 다른 페이지로 이동하거나 10초가 지나면 시작, 전역 유휴 시작 제거).
  RPM 강조 2200~3500(주황 2200부터·빨강 약 3000부터). 정비 페이지 삭제(하단 탭 5개). 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0j절.
- 2026-12-28 v2.6 (versionCode 17): 문서 기준 재점검. RPM 2200부터 항상 주황·3000부터 빨강, RPM 색 1초 유지, 자동 화면은 시동을 켤 때마다 꺼진 상태로 시작, DPF 잔량 16 g부터 빨강, 부스트 상한값 표시, 엿듣기(ATMA)가 스스로 멈추면 다시 시작,
  USB가 빠졌을 때 재확인 간격 1초. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0k절.
- 2026-12-28 v2.7 (versionCode 18): 내비 메시지 `0x84FA`(드라이브 모드)를 구독·기록하고, 바이트7 상위 니블을 잠정 "드라이브 모드" 항목(코드 숫자)으로 표시합니다.
  코드↔모드 이름은 실차 확인 전입니다. `E:\dashboard.apk`에는 v2.7을 올렸습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0l절.
- 2026-12-29 v2.8 (versionCode 19): 엔진 OBD 표준 PID 10개를 신호 확인 → **엔진** 그룹에 추가했습니다(값 50개·CSV 58열):
  엔진 부하 `0104`(빠름), 엔진 오일 `015C`·스로틀 `0111`·가속 페달 `0149`·엔진 토크 `0162`·배기가스 온도 `0178`·터보 회전수 `0174`(30초),
  레일 압력 `0159`(15초), 분사 시점 `015D`·촉매 온도 `013C`(60초). 신호 확인 그룹 단추는 7개(엔진 추가)입니다.
  새 PID 10개의 실차 응답은 다음 주행 로그로 확인합니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0m절.
- 2026-12-29 v2.9 (versionCode 20): 기본 출처를 OBD(블루투스/USB)에서 **내비로 직접 들어오는 CAN 신호**로 바꿨습니다(rpm·기어·냉각수·미션오일·락업·부스트·소모량·재생·흡기온·타이어압·배터리·대기압·엔진오일·평균연비 21개 항목).
  `eco`는 계기판 평균(0x5D7)이 기본이 되어 이름을 `계기판 평균 연비`로 바꿨고, 앱 계산(시동 후 연비)은 계기판 값이 없을 때 씁니다.
  내비 신호가 없거나 오래되면 예전처럼 OBD 어댑터 값을 씁니다. 부스트 CAN을 LG식(`0x492` b2 위4비트·b3)으로 맞추고, `0x492` 데이터4(엔진 오일 온도)를 엔진 오일에 넣었으며 DPF 잔량의 잘못된 CAN 후보는 뺐습니다.
  저장 형식 5(확인 안 한 OBD 기본 출처만 새 CAN 기본으로 이전). 0x88xx 게이트가 닫혀 있는 동안에는 값이 OBD에서 오고 연결 페이지 `안 오는 신호`에 0x316 등이 표시됩니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0n절.
- 2026-12-29 v3.0 (versionCode 21): v2.9의 "CAN 우선"을 되돌려 엔진·타이어·배터리 값은 다시 OBD 어댑터가 기본입니다(내비 CAN은 대체).
  `시동 후 연비`(앱 계산)와 `계기판 평균 연비`(0x5D7)를 따로 나눴고, 소모량을 못 받은 구간의 거리는 연비에서 뺍니다. 재생 판정은 DPF 온도(22E0F1)로 합니다.
  엿듣기(ATMA)가 계속 끊기면 필터를 좁히고 6번 안에 그만둡니다. 저장 형식 6. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0o절.
  화면별 상태와 그림은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 6절.
- 2026-12-29 v3.1 (versionCode 22): 코드 감사 수정. 폴링 slow 기아·NRC 오탐, ELM 드레인/ATMA 중지, 스니퍼 헤더·빈 응답, 재생 stale·연료 보정, AutoShow/IgnWatch/State 경계를 고쳤습니다. 저장 형식 6 그대로. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0p절.
- 2026-12-29 v3.2 (versionCode 23): 22ED27 b32~b37 배터리 블록(전류/전압/온도), 22C00B TPMS ×0.2와 뒤 두 바퀴 순서, 정차 중 빈 TPMS 응답에서 마지막 값 유지, 015C/013C/0174 무효값 숨김, `obd raw`·7A8/7CE 엿보기·22ECD0 probe 추가. 저장 형식 7. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0q절.
- 2026-12-29 v3.3 (versionCode 24): 엿듣기 수신 필터를 풀어 전체 CAN(ATMA ALL)을 받고 0x316 RPM·0x329 냉각수·0x492 부스트/오일을 CAN 대체 출처로 연결, `obd raw` 12000줄, OBD 연결 중 "어댑터 필요" 오탐 제거, `수신 N/51 · 확인 M/51` 문구, 하루 한 파일 CSV 이어쓰기(`drive_한날짜.csv`·`sig_한날짜.csv`, 헤더 변경/8MB 시 `_2`). 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0r절.
- 2026-12-29 v3.4 (versionCode 25): 시동이 켜져 있는 동안 Bluetooth/USB OBD가 연결되지 않은 상태가 60초 이어지면 앱을 종료합니다(연결되면 리셋, 끊기면 다시 60초, 시동 OFF면 취소). 종료 전 기록·상태 저장, 플로팅 DPF 창·서비스·액티비티 종료. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0s절.
- 2026-12-29 부팅 훅 수정(APK 변경 없음): 부팅 8초 뒤 두 번째 host 확인 때 USB가 이미 `usb_host`/`iap2,ncm`/adbd 정지 상태이고 `/data/ATSON`·`/data/system/usb_mode.dat`가 없으면 `setusbmode host`를 다시 부르지 않습니다. 재전환 순간 꽂혀 있던 아이폰의 CarPlay USB 연결이 끊기는 문제를 막습니다. `stinger_hook.sh`를 새 파일로 교체해야 합니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0t절.
- 2026-12-29 부팅 훅 수정 2(APK 변경 없음): 위 수정이 첫 번째 host 확인까지 생략해 USB 포트 전원/인식이 꺼지던 문제를 고쳤습니다. 첫 번째 `ensure_host`는 `setusbmode host`를 반드시 실행하고, 8초 뒤 두 번째 확인만 이미 정상이면 건너뜁니다. `stinger_hook.sh`를 새 파일로 교체해야 합니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0u절.
- 2026-12-29 ADB 직결 진단 및 MICOM 표기 정정: 내비 MICOM UART에서 0x88xx 없음, TMU_ASK_CAN_DATA(0x0723)·ASK_CAN_DATA(0x8222) 무응답, IVI 서비스에 엔진 OBD 경로 없음. 실차 MICOM은 02.04.21이며 MICO 버전 바이트 `02 04 15`의 `0x15`=21(10진)이라 기존 “02.04.15” 표기는 오류(게이트 분석 자체는 실차 02.04.21 기준 유효). 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0v절.
- 2026-12-29 부팅 훅 최종 정리(APK 변경 없음): ADB_ON 기능·test 훅·root 프로브·USB OBD helper 제거. 정상 부팅에서는 USB를 전혀 건드리지 않고(host already ok), 이전 ADB_ON 잔여 상태만 부팅 초기에 1회 정리합니다. `stinger_log.sh`와 대시보드 앱 설치·실행은 유지합니다. SD에서 `ADB_ON`을 삭제하고 `stinger_hook.sh`를 최종 훅(SHA-256 `68A610CE…`)으로 교체했습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0w절.
- 2026-12-30 v3.4.1 (versionCode 26): 엿듣기(ATMA)에서 받는 OBD 응답을 해독해 채웠습니다. `2201A0`(TCM) d[4:6] BE÷4를 RPM 대체 출처로, `22ED29` d[0:2]×0.15259를 **DPF 황**(mg)으로, `22B002` d[5]÷12.8 V를 배터리 전압 대체·d[6:9] BE24를 누적 거리 대체로 추가했습니다. `22ED05` d[30]×600/255는 **크랭크 토크(추정)** 항목으로 넣었고(다른 현대/기아 OBDb 정의·실차 변동 근거, 스팅어 정의 없음), `22B004`는 해석하지 않았습니다. 값 51→53개·CSV 59→61열, 22ED29(60초)·22ED05(30초) 능동 요청 추가. CoreTest 1153 checks·로그 재생 437 checks 모두 0 failed. APK SHA-256 `BE050F071EEC635C3BDF5056050FB5FD762CA91D61752931E6DE251B2415B9F2`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0x절.
- 2026-12-30 v3.4.2 (versionCode 27): 촉매 온도(`cat`)의 표준 `013C`가 이 차에서 `01 8E`(≈-0.2°C)만 고정이라 무효이므로, `22ED03` d[37] (bix296)·d[38] (bix304) × 4.7098 + 99 °C를 대체 출처로 추가했습니다. `22ED03`은 엿듣기에서도 몬스터게이지가 이미 요청하므로 새 요청 없이 sniff 중 촉매 온도가 표시됩니다(로그 재생 108°C). CoreTest 1159 checks·로그 재생 437 checks 모두 0 failed. APK SHA-256 `C053FAB3030F06F18C5A90F425E99A2E2C38A2E5D5D932AF50E0B594BD43DF80`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0y절.
- 2026-12-30 v3.4.3 (versionCode 28): OBD 공존 규칙을 **상대 감지 시 무송신 고정**으로 바꿨습니다. 연결 직후 600ms 무송신 엿보기(ATCFC0 필수)로 다른 진단기 OBD 요청을 확인하고, 감지되면 그 연결에서는 능동 재시도 없이 ATMA 엿듣기만 유지합니다. 능동 중에는 초기 3분 4초마다·이후 15초마다 600ms 엿보기로 몬스터게이지의 시동 후 1분 뒤 시작을 조기에 잡습니다. ATMA 불가/foreign 시 무송신 대기(SILENT)로 전환해 몬스터게이지 RPM 깨짐을 막습니다. CoreTest 1158 checks·로그 재생 437 checks 모두 0 failed. APK SHA-256 `071279F485B0AD762DFFF4A4C7619EDF3B4D7862DB76A6F8246CFA60EC775403`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0z절.
- 2026-12-30 v3.4.4 (versionCode 29): 엿듣기(SNIFF) 중 빈칸이던 항목을 12-30 실차 로그로 채웠습니다. 냉각수는 `22ED01` d[11]·`22E0F1` d[8] × 0.784314 − 50 °C(`0105`와 652쌍 평균 오차 1.4°C), 부스트는 `22ED01` d[25] × 13.72549 hPa(절대압) − 대기압, 배기가스 온도는 `22ED03` d[38] × 4.7098 + 99 °C(근사, [추정]), 가속 페달은 `22ED01` d[14] × 100/255([추정])를 대체 출처로 추가했습니다. 엔진 오일은 `22E001` d[34] / 1.3333 − 48 °C(OBDb `STINGER_EOT`)를 30초 능동 요청과 대체 출처로 넣었으나 실차 응답 미확인이고 sniff에서는 상대가 요청하지 않으면 빈칸입니다. CoreTest 1166 checks·로그 재생 487 checks 모두 0 failed. APK SHA-256 `4615ECEBA9AAA612B2FD1326644B84FF512ED4C8C6BB312515507ADD3DA76A97`를 `E:\dashboard.apk`에 넣었습니다. 항목별 표는 [`../docs/SNIFF_PIDS.md`](../docs/SNIFF_PIDS.md), 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0za절.
- 2026-12-30 v3.4.5 (versionCode 30): `22ED01` 잔여 바이트를 엿듣기 대체 출처로 추가했습니다. `rail`←d[5]×10.1 bar[추정](0159 3쌍 대조), `maf`←d[7]×rpm÷5067[추정](16쌍 평균 오차 2.28%), `flow`←d[18]×rpm×5.3537e-5[추정](정상 15/18쌍 평균 오차 2.27%, `used`·`eco`에도 반영), `bv` 예비←d[19]×0.06606+2.793[추정], `22ED94` d[4]/d[5]/d[6]을 `cool`/`cat`/`egt` 예비 출처로 추가했습니다. `Src.obdMul`로 회전수 곱셈을 지원합니다. CoreTest 1181 checks·로그 재생 487 checks 모두 0 failed. APK SHA-256 `F51DD3DE0837DF1108C9B061E86ACEC6337C25858656B4E5077758C6E689F660`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zb절, 항목별 표는 [`../docs/SNIFF_PIDS.md`](../docs/SNIFF_PIDS.md).
- 2026-12-30 v3.4.6 (versionCode 31): 검토 반영 정정. `22ED05` d[31]은 지시 토크로 확정하지 않고 **토크 관련 신호[추정]**로 보류(16비트 BE/LE 조합과 ×600/255·×600/65535 확인, 지시/마찰 토크 근거 부족). `22ED01` d[19]는 22ED27 전압 상관은 있으나 회귀 절편이 불안정해 `bv` 예비에서 제거(참고용). `22ED94` d[4]/d[5]/d[6]은 오프셋 제거 스냅샷(63≈50°C/0.784314, 21≈99°C/4.7098)으로 정리. CoreTest 1182 checks·로그 재생 487 checks 모두 0 failed. APK SHA-256 `DCAB5693251A4A485AE4D8CD8C2E89C59B1FFAA7A719A2E895F4543C7D300FAB`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zc절.
- 2026-12-30 v3.4.7 (versionCode 32): `turbo`(터보 회전수) 항목과 `0174` 요청을 삭제했습니다(항목 52개·CSV 60열·엔진 그룹 9개). `oil`(엔진 오일)은 정상·sniff 동일하게 내비 CAN `0x492` d[4]×0.75−40 °C만 쓰도록 맞추고, 정상 모드 전용 `22E001`과 무효 `015C` 요청/출처를 제거했습니다. `docs/SNIFF_PIDS.md` 표에 `UI 표시`·`페이지` 열을 추가했습니다(메인 4개 화면 36개, 신호 확인만 16개; `oil`·`thr`·`inj`는 신호 확인 → 엔진에만 표시). CoreTest 1173 checks·로그 재생 487 checks 모두 0 failed. APK SHA-256 `6C0B496D1921B99C2A115BD324DCC2CFFA1545EE193CC9E03C9DE208AE130216`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zd절.
- 2026-12-30 v3.4.8 (versionCode 33): 멀티 테마. 신호 확인 화면 상단 `테마` 단추로 분석/F1/시계 테마를 바꿉니다. 분석 테마는 기존 5탭 그대로, F1 테마는 주행과 DPF를 한 화면에 합친 게이지 화면(하단 탭바 없이 화면을 꽉 채우고 오른쪽 위 `설정` 단추로 신호 확인 화면을 엽니다), 시계 테마는 시계·주행·DPF 3탭입니다. 테마는 `theme`으로 저장되고 모르는 값은 분석으로 돌아갑니다. F1 테마는 주행과 DPF를 한 화면에 합친 게이지 화면이며, RPM 눈금은 평소 3000(넘으면 1분간 4000, 4000을 넘으면 1분간 5000), SPEED는 평소 120(넘으면 1분간 140, 최대 200까지)으로 가변한다. 락업 글자 확대, 분사량 cc/분 환산, DPF 정보(잔량·재생·온도·차압·흡기·재생 후 주행·황) 하단 배치, 미션오일 옆 냉각수, 부스트 그래프 적용. 상단 부제 자리에 시각(HH:mm), SYSTEM OK 왼편에 드라이브 모드, 가운데 GEAR 박스 아래 BOOST 그래프, 타일 순서 미션오일→냉각수→흡기온/외기온→공기량→엔진 부하, DPF 패널 전체 너비. DPF 잔량 바 제거(이름/값 카드만), DPF 구역 흡기 제거, 차압은 부스트 그래프와 같은 카드형 그래프(0~60 hPa). RPM·SPEED 가변 눈금은 1분 유지 뒤 한 단계씩(1000 rpm·20 km/h, 12초 간격) 내려가며 자연스럽게 사라진다(원호는 부드럽게 따라감). `재생 시도 16 g 기준` 글자를 빼고, 차압 그래프 왼쪽 맨 아래 줄에 공기압(앞/뒤 왼·오른, psi)을 넣었다. 맨 아래를 3분할(왼쪽 DPF 정보+차압 미니 그래프, 가운데 타이어 공기압(앞왼·앞오른/뒤왼·뒤오른 2×2), 오른쪽 배터리 전압 등)로 재정렬. 맨 아래 4블록: DPF 잔량/온도·재생 후 주행/황 | 차압 그래프(최근 60초) | 타이어 공기압·온도(위치 라벨 없음) | 배터리(전압 10~15 V 고정 + 전류 민~맥스, 한 그래프에 두 색, 60초). 공기량 타일을 1분 그래프(0.5초×120점, 눈금 40/80/120/200/400 g/s 자동)로 바꾸고, F1의 `확인 전` 글자를 뺐다. 엔진 부하 옆에 주행거리/주행시간 2단 타일을 추가하고, DPF 블록 글자를 칸 가운데 정렬, GEAR 박스는 기어 왼쪽·락업/분사량 오른쪽 2단으로 정리했다. 시계 테마 시계 화면의 시각 위에 `YYYY년 MM월 DD일 (요일)` 날짜·요일을 추가했다. F1 GEAR 박스는 기어를 박스 가득 크게 가운데, 락업 정가운데, 분사량 cc/분 단위 작게. 부스트 그래프 max는 평소 +0.5 bar, 넘으면 0.1 단위로 갱신. 그래프 max 눈금 갱신주기는 1분 — RPM 3000부터 200 단위, SPEED 100부터 20 단위, BOOST 0.5부터 0.1 단위, 줄어들 때는 역순 한 단계씩. GEAR 박스는 왼쪽 기어 크게 / 오른쪽 위 락업 / 오른쪽 아래 분사량 2단. 분사량은 `순간분사량` 라벨 / `100 cc/m` 값 2줄. 락업은 `락업` 라벨 / `ON·OFF` 값 26px 2줄. 마지막 타일(226px) 안에서 왼쪽 주행정보(주행거리/주행시간), 오른쪽 평균연비/소모연료량 2단. F1 상단 시각 옆에 년도·날짜·요일(2026-12-30 (수)). 드라이브 모드 칩은 스팅어 기준 영어 이름(1 COMFORT, 2 ECO, 3 SPORT, 4 CUSTOM, 5 SMART), 1~5 밖의 값은 직전 유효값 유지. 시계 테마에 설정 탭(시계·주행·DPF·설정)을 추가해 설정→테마로 다른 테마로 나갈 수 있다. 부팅 시에는 마지막 선택 테마 유지. 신호 확인 8번째 `설정` 버튼으로 연결 페이지(연결 상태만)와 설정 페이지(테마·UI 강화·자동 화면·기록 복사)를 분리. F1·시계 테마의 설정은 설정 페이지로 바로 연결. CoreTest 1232 checks·로그 재생 487 checks·테마 렌더(ThemeShot) 154 checks 모두 0 failed/0 layout problems. 로컬 APK SHA-256 `E5CC80A46D433A4977B0BF271A6B4288F6F494DA3BCDB98C4C579F84F6B00782`. **SD카드(`E:\dashboard.apk`)와 GitHub에는 사용자 OK 전까지 넣지 않았습니다.** 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0ze절.
- 2026-12-30 v3.4.9 (versionCode 34): 12-30 오후 실차 로그 분석 반영. 엿듣기에서 22B002가 1~2Hz로 들어올 때 남은 연료가 45.5~56.5L로 출렁이던 문제를 시간 기준 0.5L/분 제한으로 고쳤습니다. 부스트 게이지 눈금을 −0.8~+2.0 bar(관측 1.757 bar), F1 차압 그래프를 60~300 hPa 가변 눈금(관측 171.8 hPa)으로 확장했습니다. ATMA가 6번 자가 중단되면 영구 무송신 대기 대신 60초 뒤 ALL 필터로 재시도합니다(CAN 송신 없음). `22ED05` d[22]는 P/N=0·D=1, `ctq` 최대 437.647 Nm(공식 440 Nm), TPMS 4바퀴 실제 값 수신을 확인했습니다. CoreTest 1241 checks·로그 재생 487 checks 모두 0 failed. APK SHA-256 `16149F8DF66D0315A7DE0710D13A534ED3EFA8F32C7A83E3AC407E0710954E85`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zf절.
- 2026-12-30 v3.4.10 (versionCode 35): 저녁 로그 재점검. v3.4.9 연료 필터가 실제로 1,520표본에서 0.5L 이상 변동 0회를 기록함을 확인했습니다(오후 이전 앱 1,251회). `22ED05` d[22]가 `2201A0` d[21] 기어 단수와 160/162쌍 일치해 기어 단수[검증]로 정정했습니다. `obd raw` 12000줄 상한이 약 100초에 걸리는 문제를 보완해, 상한 뒤에는 완성 OBD 응답을 `obd msg <CMD> <HEX>`로 명령별 1초 1개·최대 30000줄 기록합니다(CAN 송신 없음). CoreTest 1241·로그 재생 487·ThemeShot 154 checks 모두 0 failed. APK SHA-256 `731BE83CA50650C686C168B33BCCA68D8E253D880DBA960B656754B76ACB858B`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zg절.
- 2026-12-30 v3.4.11 (versionCode 36): 상세 로그(`obd raw`/`obd msg`)를 연결당 약 10분으로 제한했습니다. 주행 CSV(50분≈0.4MB)와 이벤트 로그는 계속 남고, SD 여유 19.6GB·120초 증분 복사라 SD 부하는 크지 않습니다. CoreTest 1241·로그 재생 487·ThemeShot 154 checks 모두 0 failed. APK SHA-256 `3698960BC00055639C3B39536BDFC5F310F2C9A6528073578C2F981473984DCD`를 `E:\dashboard.apk`에 넣었습니다. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zh절.
- 2026-12-31 v3.4.11 F1 개편: 1번 게이지+그래프 한 화면(RPM·SPEED 게이지, GEAR 높이 90·락업 + 순간분사량 2단/순간 토크 2단, 가운데 BOOST·공기량·차압·배터리 그래프 4개, 왼쪽 미션오일/냉각수/흡기외기 + DPF 2×3(잔량·온도·DPF 전단 d38 / 재생 후 주행·황·차압), 오른쪽 주행정보 2×3(주행거리·평균연비·남은연료 / 주행시간·소모연료량·주행가능거리)+타이어, 드라이브 칩 접두어 삭제), 2번 최근 3분 추이(가운데 축 위=속도 막대+반투명 엔진 부하 fill·아래=RPM 막대+토크 선 그래프, 시간은 우측→좌측), 3번 다이노 그래프(RPM 1000~4500·500 눈금, 마력 PS 실선·토크 Nm 점선, 36 RPM×3 부하=108셀 월 누적, 부하 3종 범례 `부하량 : 저(파랑)·중(초록)·고(빨강)` 동시 곡선·hit≥3 셀만 표시·최대점 동그라미, `dyno_YYYY-MM.csv` 월별 저장, 상단 마력(실선)/토크(점선) 스와치, 터치로 PS↔HP·Nm↔kgf·m 전환, 최대 마력 왼쪽·최대 토크 오른쪽, 아래 상태바 없이 그래프 확대, 실시간 셀 흰 고리 반짝). 기존 그래프 4개 페이지는 1번으로 복원, 맨 위 F1 버튼 1→2→3→1. CoreTest 1325·로그 재생 487·ThemeShot 210 checks 0 failed. 자세한 내용은 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md) 0zi절.
- 자세한 파일별 변경과 OBD 요청표는 [`../docs/CHANGELOG.md`](../docs/CHANGELOG.md)에 전부 적었습니다.
- `LOG_COPY`는 그대로입니다. `stinger_hook.sh`, `stinger_log.sh`는 v1.5에서 바뀌었습니다(최신 파일로 교체 필요).

