# CarPlay 지도 가이드 → HUD 전달 경로

이 문서는 2018 Kia Stinger Gen5(LGE `koecn`)에서 **CarPlay 지도 앱(네이버지도 등)의 경로 안내를 클러스터/HUD로 전달하는 경로**와 대시보드 앱 `HudBridge` 구현을 정리한다.

- 대상 ROM: `C:\Users\sunwoo\Downloads\NaU\Stinger_Navigation\upgrade.lgk` (최종 ROM, 02.04.15 MICO)
- 분석 소스: `HKMC_Navi_GEN5_LGE_ExSL.odex` 디컴파일(`com.mnsoft.navi.*`), `framework/com.lge.ivi.odex`, 실차 `micomd` 로그
- 구현 위치: `stinger-dashboard` 대시보드 앱 (v3.5.0 / versionCode 46, `HudBridge.java`)

---

## 1. 전체 경로

```text
iPhone / CarPlay 지도 앱
   │  iAP2 Route Guidance
   ▼
HW301 브리지 동글
   │  UDP 38888 ("STG1" + iAP2 TLV)
   ▼
헤드유닛 대시보드 앱
   ├─ Hud.java       : 경로/턴/거리/도로명/목적지명 파싱
   ├─ HudWindow.java : 내비 화면에 표시
   ├─ HudLog.java    : E:\StingerDash\log\hud.log 기록
   └─ HudBridge.java : 클러스터/HUD TBT 메시지로 변환
          │
          ▼
IVIMessageManager.send()
   │
   ▼
micomd ServicePort  \x04d1 / \x04e0
   │
   ▼
MICOM → CAN → 클러스터
   │
   ▼
HUD (클러스터 TBT를 공유/전달받는 것으로 추정)
```

**중요:** 헤드유닛 ROM에 HUD 전용 출력 메시지는 없다. 순정 내비게이션도 클러스터 TBT 메시지(`0x4d1`, `0x4e0` 등)를 MICOM으로 보내고, HUD는 클러스터가 받는 이 TBT 신호를 사용하는 구조로 보인다.

---

## 2. CarPlay → 헤드유닛 (UDP 38888)

HW301 브리지가 iAP2 Route Guidance 메시지를 UDP `38888`로 전달한다.

```text
"STG1" | BE16 메시지 ID | BE16 길이 | iAP2 메시지
iAP2 메시지 = 40 40 | BE16 전체 길이 | BE16 ID | TLV들
TLV = BE16 길이 | BE16 ID | 값
```

| 메시지 ID | 이름 | 내용 |
|---|---|---|
| `0x5201` | RouteGuidanceUpdate | 경로 상태, 현재 도로명, 목적지, 남은 거리/단위, 차선 정보 |
| `0x5202` | RouteGuidanceManeuver | 회전 타입, 안내 문구(`desc`), 다음 도로(`after`), 거리/단위 |
| `0x5203` | RouteGuidanceStop | 경로 안내 종료 |
| `0x5204` | Lane Guidance | 차선 안내 |

`Hud.java`가 이를 파싱해 `Hud.Snap`을 만든다. 대시보드 앱은 이 값으로:

- 화면(`HudWindow`)에 CarPlay HUD 정보를 표시
- `hud.log`에 `R ...` 줄 기록
- `HudBridge`를 통해 클러스터/HUD로 전송

`hud.log` 예:

```text
R 1798696637151 id=0x5202 n=83 active=1 route=1 type=2 dist=62 road=우회전 next=1 cur=- after=우회전 desc=62m pkts=13
```

---

## 3. 헤드유닛 → 클러스터/HUD 메시지

순정 내비 `NaviClusterManager`가 사용하는 경로와 동일하다.

| IVI ID | 클래스 | 역할 |
|---|---|---|
| `0x4d1` | `CanCluPe02Evt` | 턴 표시 타입/방향/남은 거리/스케일/보조도로/바 그래프 |
| `0x4d0` | `CanCluP00Evt` | 목적지까지 거리/시간/방위 |
| `0x4e0` | `CanHuCluTpRx` (CAN TP `0x49b`) | 턴/교차로명·목적지명 UTF-16LE 텍스트 |
| `0x4da` / `0x4d4` | `CanCluPe07Evt` / `CanCluPe11Evt` | 경고/단속카메라 |
| `0x4dc` | `CanCluPe10Evt` | 카메라 거리 |
| `0x4b4` / `0x41d` | `HuNaviE00` / `CanHuNaviE01Evt` | SLIF/차선 |

### 3.1 `CanCluPe02Evt` — `0x4d1` (8 B)

| 바이트 | 필드 | 의미 |
|---|---|---|
| b0 | `tbtDisplayType` | 표시 타입. `13(0x0d)=TURN`, `8=NO_ROUTE_GUIDANCE_COMPASS`, `31=U_TURN`, `47=SCHEMATIC_DIAGRAM` 등 |
| b1..b2 | `tbtSideStreet` | 보조도로 코드, `0xFFFF` invalid |
| b3 | `tbtDirection` | 방향/턴 코드. `tbtDisplayType=8`일 때는 나침반 방위각(약 5.625° 단위) |
| b4..b5 | `tbtDistanceTurnPoint` | 남은 거리 정수부 (big-endian) |
| b6[7:4] | `tbtScale` | 0=m, 1=km, 2=mile, 3=feet, 4=yard, 5=invalid |
| b6[3:0] | `tbtCombinedSideStreet` | 0=없음, 1=RIGHT, 2=LEFT, 3=BOTH_SDID |
| b7[7:4] | `tbtBarGraphLevel` | 바 그래프 레벨 |
| b7[3:0] | `tbtDistanceToTurnPoint` | 남은 거리 소수 1자리 |

순정 내비 로그에서 거리는 `정수부.소수부`로 표시된다. 예: b4..b5=`0x003e`(62), b7[3:0]=0 → 62.0.

실차 로그 예:
```text
ServicePort ->: \x04d1 [08 00 00 2a 00 00 00 00]
```
→ `tbtDisplayType=8`(비경로 나침반), `tbtDirection=0x2a`(방위각), 거리 0.

### 3.2 `CanCluP00Evt` — `0x4d0` (8 B)

| 바이트 | 필드 | 의미 |
|---|---|---|
| b0[7:4] | `nvEstDistUnit` | 0=m, 1=km, 2=mile, 3=invalid |
| b0[3:0] | `nvEstDistF` | 거리 소수부 |
| b1 | `nvEstHour` | 예상 시간(시) |
| b2 | `nvEstMin` | 예상 시간(분) |
| b3 | `nvEstAzimuth` | 방위각 |
| b4..b5 | `nvEstDistL` | 목적지까지 거리 |
| b6[7:4] | `nvEstPointType` | 0=목적지, 1~4=경유지 |
| b6[3:2] | `nvEstimTimeFormat` | 0=none, 1=12h, 2=24h |
| b6[1:0] | `nvEstimTimeType` | 0=none, 1=ETA, 2=남은 시간 |

실차 로그 예:
```text
ServicePort ->: \x04d0 [f0 ff ff 2d 00 00 ff 00]
```

### 3.3 `CanHuCluTpRx` — `0x4e0` + CAN TP `0x49b` (텍스트)

`compose()`는 `[canTpId_hi, canTpId_lo, tpData...]`를 만든다. 내비 텍스트는 `canTpId=0x49b`이므로 ServicePort에는 `04e0 [04 9b ...]`로 보인다.

- 턴/교차로명: `tpData = F0 + UTF-16LE(text)` (일부 vendor는 UTF-16LE만)
- 목적지명: `tpData = F4 + (index<<4) + UTF-16LE(text)`
- 클리어: `F0 00 00` / `F4 00 00`
- `tpData` 최대 255바이트, 한글은 UTF-16LE 2바이트/자

예:
```text
턴명 "우회전" → 04e0 [04 9b f0 ec 9a b0 ed 9a 8c ec a0 84]
목적지 "집"   → 04e0 [04 9b f4 00 11 c6]
```

### 3.4 IVI → MICOM

```text
IVIMessageManager.send(IVIMessage)
  → IIVIMessageService.sendObject(...)
  → micomd ServicePort ->: \x04d1 / \x04d0 / \x04e0 [...]
  → MICOM → CAN → 클러스터/HUD
```

실차 로그에서 `0x4d0`/`0x4d1`/`0x4e0`가 실제로 ServicePort에 나타난다.

---

## 4. 구현: `HudBridge`

`stinger-dashboard` 앱에 `HudBridge.java`를 추가했다. `HudLink`가 UDP 패킷을 받아 `Hud.feed()` 후 `Hud.Snap`을 만들면 `HudBridge.onSnap()`이 클러스터 메시지를 보낸다.

### 4.1 `Hud.Snap` 확장

`Hud.java`의 `Snap`에 클러스터 메시지용 raw 값을 추가했다.

- `rawDistance`, `rawUnit`: `distance` 문자열과 같은 거리/단위의 raw 값
- `destination`: `0x5201` 목적지명

### 4.2 매핑

| `Hud.Snap` | 클러스터/HUD |
|---|---|
| `active`, `routeState`, `type` | `0x4d1` `tbtDisplayType` |
| iAP2 `type` | `0x4d1` `tbtDirection` |
| `rawDistance` + `rawUnit` | `0x4d1` 정수부/소수 1자리 + `tbtScale` |
| `road` / `desc` | `0x4e0` 턴/도로명 텍스트 |
| `destination` | `0x4e0` 목적지명 텍스트 |
| 경로 종료/만료 | `0x4e0` 클리어 + `0x4d1` `NO_SYMBOL` |

거리 단위 변환:

| iAP2 `rawUnit` | 클러스터 `tbtScale` |
|---:|---:|
| 0 = km | 1 = km |
| 1 = miles | 2 = mile |
| 2 = meters | 0 = meter |
| 3 = yards | 4 = yard |
| 4 = feet | 3 = feet |

초기 `tbtDisplayType` 매핑:

- 좌/우회전·기타 턴: `TURN(13)`
- 유턴: `U_TURN(31)`
- 회전교차로: `ROUNDABOUT_TRS_RIGHT(27)`
- 목적지/도착: `NEAR_DESTINATION(4)` / `ARRIVED(3)`
- 직진/기본: `FOLLOW_STREET(11)`
- 경로 없음/종료: `NO_SYMBOL(0)`

초기 `tbtDirection` 매핑(미검증):

```text
좌회전 3, 우회전 2, 직진 1, 유턴 6, 회전교차로 11, 도착 0
```

> 이 값들은 `HuNaviP00`/`CanHuScc01`의 `nextTurnType` 코드(0 DEFAULT, 1 STRAIGHT, 2 RIGHT, 3 LEFT, 6 U_TURN, 11 ROTARY_ENTRY)를 초기값으로 사용한 것이다. `0x4d1`의 실제 클러스터 턴 코드표는 실차 미검증이므로, HUD 화살표가 다르면 이 매핑을 조정해야 한다.

### 4.3 프레임워크 접근

`HudBridge`는 컴파일 의존성을 피하기 위해 리플렉션으로 호출한다.

```text
com.lge.ivi.IVIMessageManager.getInstance(context)
com.lge.ivi.IVIMessageManager.send(IVIMessage)
com.lge.ivi.message.CanCluPe02Evt
com.lge.ivi.message.CanHuCluTpRx
```

전송 실패/클래스 없음은 앱을 죽이지 않고 `hud.log`에 `B ... FAIL ...`로 기록한다.

### 4.4 로그

`HudLog.bridge()`가 같은 `hud.log`에 `B ...` 줄을 추가한다.

```text
B ... IVIMessageManager ready
B ... d1 active=1 route=1 type=2 display=13 dir=2 dist=62.0 scale=0 road=우회전 dest=...
B ... tp turn=우회전
B ... tp dest=...
B ... clear
```

확인:
- SD `E:\StingerDash\log\hud.log`의 `B ...` 줄
- `adb logcat`의 `micomd ServicePort ->: \x04d1 / \x04e0`

---

## 5. 현재 상태와 한계

- **ROM 수정 불필요:** 클러스터 TBT 경로는 순정 ROM에 이미 존재하므로, 대시보드 앱 APK만 교체하면 된다.
- **구현된 것:** `0x4d1` + `0x4e0` (턴/거리 + 도로명/목적지명). `0x4d0`(목적지까지 거리/시간)은 아직 미구현.
- **HUD 텍스트 표시 여부:** HUD가 `0x4e0` 도로명/목적지명까지 표시하는지, `0x4d1` 화살표/거리만 표시하는지는 클러스터/HUD 펌웨어 영역이라 미확인.
- **순정 내비와 충돌:** 순정 내비가 동시에 TBT를 보내면 마지막 writer가 이긴다. CarPlay 활성 중 순정 내비 TBT 억제/양보가 필요할 수 있다.
- **앱 권한:** 일반 앱이 `IVIMessageManager.send()`를 호출할 수 있는지 실차 확인 필요. 막히면 시스템 권한/다른 주입 경로가 필요하다.
- **`tbtDirection` 코드표:** 실차 미검증.
- **실차 검증:** APK 빌드/SD 복사 완료. 차량 부팅 후 `hud.log`의 `B ...` 줄과 클러스터/HUD 표시 확인 필요.
