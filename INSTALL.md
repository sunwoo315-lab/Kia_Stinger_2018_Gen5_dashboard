# 설치 및 사용 가이드

대상: 2018 Kia Stinger (CK) 표준형 5세대 내비 (`LGE koecn`, TCC893X, Android 4.2.2)
펌웨어 기준: `CK.KOR.SOP.061.250114.STD_M`

> 이 저장소에는 순정 펌웨어/지도 데이터는 포함되지 않습니다. 사용자가 정식 경로로 받은 순정 업데이트 패키지로
> 직접 ROM을 빌드해야 합니다(빌드는 [`docs/BUILD.md`](docs/BUILD.md) 참고).
> 대시보드 앱은 [`apps/`](apps/)에 소스·릴리스 APK(`apps/dashboard.apk`)·문서가 분리되어 있습니다.
> 순정 ROM 다운로드부터 mod ROM 빌드·SD 카드 배치까지 단계별 안내는 [`docs/NAV_UPDATER_GUIDE.md`](docs/NAV_UPDATER_GUIDE.md)를 보세요.

**ROM 빌드 (Windows, 일반 사용자):** PowerShell 5.1만 있으면 됩니다. 순정 `upgrade.lgk`와
`Stinger_Navigation.ver`를 준비한 뒤:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\rom\build\Build-Rom.ps1 `
  -StockLgk "D:\stock\upgrade.lgk" -StockVer "D:\stock\Stinger_Navigation.ver" -OutDir ".\Stinger_SD_build"
```

`Stinger_SD_build\`에 `upgrade.lgk`, `Stinger_Navigation.ver`, `stinger_hook.sh`가 생성됩니다.
순정 펌웨어 해시가 다르면 자동으로 중단됩니다.

## 1. 준비물 / 백업

- 순정 `upgrade.lgk`, `Stinger_Navigation.ver` 원본 (복구용, 최소 2곳에 보관)
- 개조 ROM: `upgrade.lgk`, `Stinger_Navigation.ver`
- SD 부팅 훅: `stinger_hook.sh` (V2 권장)
- 대시보드 앱: [`apps/dashboard.apk`](apps/dashboard.apk) (v3.4.10, 직접 빌드하려면 [`apps/README.md`](apps/README.md))
- 상시 꽂혀 있는 차량용 SD 카드 (지도 데이터 포함)

## 2. SD 카드 레이아웃 (실차 확인됨)

차량의 `Kia Navigation Updater` 또는 탐색기로 순정 패키지를 SD에 복사하면, SD 루트에는
`Stinger_Navigation` 폴더가 아니라 **그 내용물이 바로** 들어갑니다.

```
SD 카드 루트 (= /storage/sdcard1)
├─ upgrade.lgk               ← 빌드한 개조 ROM으로 교체
├─ Stinger_Navigation.ver    ← 빌드 시 갱신된 .ver로 교체
├─ stinger_hook.sh           ← SD 부팅 훅 (최종 V2)
├─ dashboard.apk             ← 대시보드 앱 (apps/dashboard.apk, 훅 V2가 자동 설치/실행)
├─ stinger_log.sh / LOG_COPY ← (선택) 앱 로그 SD 자동 복사 — apps/sd-card/ 참고
├─ BIN/ DATA/ vr2_6/ swversion/   ← 순정 지도 데이터 (손대지 않음)
└─ HKMC_Navi_LCN.apk
```

### SD 복사 시 주의 (PC `Navigation Updater`)

- PC `Kia Navigation Updater`의 "SD 카드로 복사"는 **순정 상태의 다운로드 폴더로만** 사용하세요.
  이 앱은 `.ver`의 CRC/크기를 서버 INF와 대조하고 복사 후 검증도 수행합니다.
- 앱으로 순정 복사를 끝낸 뒤, **SD 위에서 직접** `upgrade.lgk` / `Stinger_Navigation.ver`를
  빌드본으로 교체하고 `stinger_hook.sh` / `dashboard.apk`를 추가하세요.
- 앱을 종료한 상태에서 SD를 안전하게 제거(`USB 안전하게 제거`)한 뒤 차량에 꽂으세요.

## 3. 차량 업데이트

1. 시동을 걸거나 ACC를 유지하고(가능하면 배터리 충전 상태) SD를 차량에 꽂습니다.
2. 차량 UI의 업데이트 메뉴(설정 → SW 정보/업데이트 등, 평소 SD로 펌웨어 업데이트하던 메뉴)에서
   **업데이트 실행**.
3. "이미 같은 버전" 경고가 나오면 **재설치/계속**을 선택합니다.
4. 진행 중에는 **전원을 끄거나 SD를 분리하지 마세요.** 완료 후 자동 재부팅까지 기다립니다.

## 4. 부팅 훅 동작

`/system/bin/changebootpart.sh`가 부팅 완료(`sys.boot_completed=1`) 시
`/storage/sdcard1/stinger_hook.sh`를 백그라운드로 실행합니다. 최종 V2 훅(2026-12-29) 기준:

- **ADB_ON/USB 스위치 없음**: 최종 훅은 `ADB_ON` 생성/인식, USB device ADB 전환, USB OBD helper를 지원하지 않는다. 평소 부팅은 순정 host/CarPlay 상태(`iap2,ncm`, `setusbmode host`)를 유지한다.
- **예전 V1 상태 1회 정리**: `/data/ATSON`·`/data/system/usb_mode.dat`가 있거나 USB 모드가 host/`iap2,ncm`가 아니거나 `adbd`가 돌고 있으면 첫 부팅 때 한 번만 `stop adbd`·파일 삭제·`setprop persist.sys.usb.config iap2,ncm`·`setusbmode host`로 정리한다.
- `/data/local/tmp`의 예전 프로브 파일을 정리한다.
- SD 루트에 `stinger_log.sh`가 있으면 실행한다.
- **앱 설치/실행**: `/storage/sdcard1/dashboard.apk`의 MD5를 `/data/local/stinger/dashboard.md5`와 비교해 미설치이거나 해시가 다를 때만 `pm install -r` 실행(`pm install` 출력에 `Success`가 있고 패키지 경로가 있을 때만 MD5 저장). 이후 매 부팅 `com.stinger.dashboard/.MainActivity`를 최대 4번 시도해 실행한다. **같은 APK면 매 부팅 재설치하지 않는다.**
- 로그: `/data/local/stinger/hook.log`
- 앱의 OBD·USB·로그 설명은 [`apps/README.md`](apps/README.md), [`apps/docs/CHANGELOG.md`](apps/docs/CHANGELOG.md) 참고.

## 5. ADB / USB OBD 참고

- 최종 V2 훅에는 `ADB_ON`으로 켜는 USB device ADB 기능이 없다. 차량의 OBD 포트/블루투스 OBD 설정은 [`apps/README.md`](apps/README.md)를 본다.
- [`docs/ADB.md`](docs/ADB.md)의 `ADB_ON` 스위치 설명은 **레거시 V1 훅 전용 역사 기록**이다. 현재 설치에 적용하지 않는다.
- 노트북 ADB 연결이 필요하면 별도 개발용 ROM/훅을 검토해야 하며, 일반 설치 가이드의 범위가 아니다.

## 6. 복구

- 원본 `upgrade.lgk` + `Stinger_Navigation.ver`로 동일하게 다시 업데이트하면 순정으로 복구됩니다.
- 예전 `ADB_ON` 파일이 SD 루트에 남아 있으면 삭제한다(최종 V2 훅은 이 파일을 사용하지 않는다).
- 업데이트 중 문제가 생기면 전원을 유지한 채 화면 문구를 확인하고, 순정 ROM으로 재시도하세요.

## 7. 업데이트 후 확인 체크리스트

- [ ] 정상 부팅, CarPlay(또는 무선 CarPlay 동글) 동작
- [ ] `getprop persist.sys.usb.config` = `iap2,ncm`
- [ ] `/data/ATSON`, `/data/system/usb_mode.dat` 없음
- [ ] `dashboard.apk` 자동 설치/실행 및 재부팅 후 유지
- [ ] (선택) SD 로그를 켰다면 `LOG_COPY`가 있을 때만 `StingerDash\`에 로그가 복사됨
- [ ] `/data/local/stinger/hook.log`에 훅 동작 기록이 남음(확인 가능한 경우)
