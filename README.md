# MC_hardcore

Minecraft Java Edition 26.4.1 기반 Spigot 서버 프로젝트다. 주요 플러그인인 **SharedLives**는 서버에 접속한 플레이어가 하나의 목숨 수를 공유하도록 관리한다.

- 최신 버전: **1.2.10**
- [SharedLives 다운로드](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.10/SharedLives-1.2.10.jar)
- [SHA-256 체크섬](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.10/SharedLives-1.2.10.jar.sha256)
- [변경 이력](SharedLives/CHANGELOG.md)

## 기능

사망하면 설정한 수만큼 공유 목숨이 차감된다. 남은 목숨은 사망 순서대로 FIFO 대기열에 배정하며, 이미 배정한 목숨은 예약해 중복 사용을 막는다.

부활권을 받은 플레이어는 정상적으로 리스폰한 뒤 관전 모드에서 3초 카운트다운을 진행한다. 카운트다운이 끝나면 저장된 리스폰 위치로 이동하고 서바이벌 모드로 돌아온다. 대기열과 목숨 수는 설정 파일에 저장해 서버를 재시작해도 복구한다.

사망 시 공유 목숨을 차감하고 해당 사망에 사용된 목숨으로 부활권을 배정한다. 따라서 공유 목숨이 1개 남은 상태에서 사망하면 잔액은 0개가 되지만 해당 플레이어는 부활한다. 이미 부활을 기다리는 플레이어가 있다면 FIFO 순서에 따라 먼저 부활권을 배정한다.

공유 목숨이 0개가 된 것만으로 게임이 끝나지는 않는다. 이후 다시 사망한 플레이어는 부활권을 받지 못하고 관전 모드가 된다. 기본 `dead` 모드에서는 사망한 플레이어만 관전한다. `/lives gameover all` 모드에서는 목숨이 0개인 상태에서 추가 사망이 발생한 순간 게임 종료 메시지를 보내고 모든 플레이어를 관전 모드로 전환한다. `/lives remove`나 `/lives set 0`으로 목숨을 0으로 변경하는 것만으로는 게임이 종료되지 않는다.

공유 목숨은 기본적으로 Action Bar에 표시한다. 다른 플러그인이나 바닐라가 실제 액션바 또는 Action Bar 형식의 시스템 메시지를 특정 플레이어에게 보내면 해당 플레이어만 기본 5초 동안 공유 목숨 표시를 멈춘다. 이 대기 시간은 플레이어마다 따로 관리하며, 다른 플레이어의 표시는 영향을 받지 않는다. 탑승자 목록 변경 패킷은 액션바 메시지로 취급하지 않는다.

## 커스텀 아이템

### 귀환 나침반

제작대 3×3 칸에 나침반 1개와 엔더 진주 2개를 놓으면 된다. **재료의 위치와 순서는 상관없다.** 세 재료를 어느 칸에 배치하든 귀환 나침반을 제작할 수 있으며 자수정 조각은 필요하지 않다.

`C`는 나침반, `P`는 엔더 진주다. 레시피 북에는 무형식 조합 하나로 표시된다.

귀환 나침반은 **제작자나 특정 플레이어에게 귀속되지 않는다.** 다른 플레이어에게 건네도 정상적으로 사용할 수 있으며, 우클릭한 플레이어 자신의 마지막 사망 위치로 이동한다. 따라서 전달받은 플레이어에게도 사망 기록이 있어야 한다. 마지막 사망 위치가 없거나 해당 월드가 로드되지 않았다면 이동하지 않고 아이템도 소모하지 않는다.

사망 시 일반 인벤토리, 보조 손, 꾸러미 안에 있는 귀환 나침반을 보존하고 부활이 완료되면 해당 플레이어에게 돌려준다. 이동에 성공한 경우에만 우클릭한 나침반 1개를 소모한다.

### 생명의 결정

황금 당근을 제작대 중앙에 놓고 상하좌우에 다이아몬드 4개를 배치해 제작한다.

```text
  D
D G D
  D
```

`D`는 다이아몬드, `G`는 황금 당근이다. 모서리 4칸은 비워 둬야 한다. 조합 결과는 네더의 별 모양의 커스텀 아이템인 '생명의 결정'이다. 우클릭하면 공유 목숨 1개가 추가된다. 부활 대기자가 있으면 FIFO 순서에 따라 먼저 부활권을 배정한 뒤 아이템을 소모한다. 이전 버전에서 제작한 황금 사과 모양의 생명의 결정도 계속 사용할 수 있다.

## 설치

필수 환경:

- Minecraft Java Edition 26.4.1
- 해당 버전에 맞는 Spigot 26.4.1
- Java 25 이상
- PacketEvents 2.15.1 Spigot 빌드

1. [SharedLives 1.2.10 JAR](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.10/SharedLives-1.2.10.jar)을 받는다.
2. [PacketEvents 2.15.1 Spigot 빌드](https://modrinth.com/plugin/packetevents/version/qayhOCO2)를 받는다.
3. 두 JAR 파일을 서버의 `plugins` 폴더에 넣고 서버를 재시작한다.

PacketEvents는 SharedLives에 포함되어 있지 않으므로 별도로 설치해야 한다. PacketEvents 2.15.1은 Minecraft 26.4 지원을 명시한다. Spigot 개발자는 26.4.1이 26.4와 플러그인 호환된다고 안내했다.

SharedLives 1.2.10은 Spigot 26.4.1 API를 기준으로 빌드하며 `plugin.yml`의 `api-version`도 26.4.1로 설정했다. 서버 내부 구현(NMS)에 의존하지 않고 Bukkit 공개 API와 PacketEvents API를 사용한다. Spigot 26.4.1에서는 일부 enum 변경이 안내되어 있으므로, 해당 버전 API로 다시 컴파일하고 자동화 테스트를 수행한다. 실제 26.4.1 서버에서의 플레이 테스트는 별도 확인이 필요하다.

## 명령어

| 명령어 | 기능 |
|---|---|
| `/lives` | 공유 목숨과 게임 종료 방식 확인 |
| `/lives set <수>` | 공유 목숨을 지정한 수로 설정 |
| `/lives add <수>` | 공유 목숨 추가 |
| `/lives remove <수>` | 공유 목숨 차감 |
| `/lives reset` | `starting-lives` 값으로 초기화 |
| `/lives reload` | 설정 파일 다시 불러오기 |
| `/lives gameover` | 현재 게임 종료 방식 확인 |
| `/lives gameover dead` | 게임 종료 후 사망한 플레이어만 관전 모드로 전환 |
| `/lives gameover all` | 게임 종료 후 모든 플레이어를 관전 모드로 전환 |

**권한:** 현재 `plugin.yml`에는 명령어 권한이 따로 지정되어 있지 않다. OP가 아닌 플레이어도 목숨 설정과 변경을 포함한 모든 명령어를 사용할 수 있다.

## 설정

첫 실행 후 `plugins/SharedLives/config.yml`이 생성된다.

```yaml
config-version: 2

starting-lives: 6
death-cost: 1

respawn:
  immediate-respawn: true

display:
  action-bar:
    enabled: true
    interval-config-version: 2
    interval-ticks: 20
    quiet-period-ticks: 100
    format: "&e공유 목숨: &c%lives%"

game-over:
  force-all-spectators: false
  triggered: false # 플러그인이 관리하는 게임 종료 확정 상태
```

| 설정 | 기본값 | 설명 |
|---|---:|---|
| `starting-lives` | `6` | 최초 시작 및 `/lives reset`에 사용할 목숨 수 |
| `death-cost` | `1` | 사망 시 차감할 목숨 수. `0`이면 차감하지 않는다. |
| `respawn.immediate-respawn` | `true` | 즉시 리스폰 게임 규칙 사용 여부 |
| `display.action-bar.enabled` | `true` | 공유 목숨 Action Bar 표시 여부 |
| `display.action-bar.interval-ticks` | `20` | 표시 갱신 주기. 20틱은 1초다. |
| `display.action-bar.quiet-period-ticks` | `100` | 다른 액션바 메시지를 감지한 뒤 표시를 멈출 시간. 100틱은 5초다. |
| `display.action-bar.format` | `&e공유 목숨: &c%lives%` | 표시 형식. `%lives%`, `%death-cost%` 변수를 사용할 수 있다. |
| `game-over.force-all-spectators` | `false` | 게임 종료가 확정됐을 때 생존자도 관전 모드로 전환할지 결정한다. 목숨이 0개가 된 뒤 추가 사망이 있어야 게임 종료가 확정된다. |
| `game-over.triggered` | `false` | 플러그인이 관리한다. 전체 관전 모드에서 목숨 0인 상태의 추가 사망으로 게임 종료가 확정됐는지 저장한다. 직접 수정하지 않는 것이 좋다. |

`config-version`과 `interval-config-version`은 플러그인이 관리한다. 이전 기본값인 목숨 3개와 액션바 2틱을 사용하던 기존 설정은 각각 6개와 20틱으로 자동 변경된다. 예전 기본값과 동일한 값을 직접 지정했는지는 구분할 수 없어 해당 사용자 설정도 변경될 수 있다.

`respawn.immediate-respawn`이 `true`이면 플러그인이 활성화된 동안 월드의 즉시 리스폰 규칙을 적용하고, 비활성화될 때 원래 값으로 복구한다.

## 빌드 및 테스트

Java 25와 Maven이 필요하다.

```bash
cd SharedLives
mvn --batch-mode clean verify
```

빌드 결과는 `SharedLives/target/SharedLives-1.2.10.jar`에 생성된다. GitHub Actions도 같은 명령으로 컴파일, 단위 테스트, JAR 패키징을 검증한다.
