# MC_hardcore

Minecraft Java Edition 26.3 기반 Spigot 서버 프로젝트다. 주요 플러그인은 여러 플레이어가 목숨을 공유하는 **SharedLives**다.

- 최신 버전: **1.2.1**
- [SharedLives 다운로드](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.1/SharedLives-1.2.1.jar)
- [SHA-256 체크섬](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.1/SharedLives-1.2.1.jar.sha256)
- [전체 변경 이력](SharedLives/CHANGELOG.md)

## 기능

모든 플레이어가 하나의 목숨 수를 공유한다. 사망하면 설정된 수만큼 목숨이 차감되고, 남은 목숨은 FIFO 대기열에 따라 먼저 사망한 플레이어에게 배정된다. 배정된 목숨은 예약되므로 다른 플레이어가 중복해서 사용할 수 없다.

부활권을 받은 플레이어는 정상적으로 리스폰한 뒤 관전 모드에서 3초 카운트다운을 진행한다. 카운트다운이 끝나면 저장된 부활 위치로 이동하고 서바이벌 모드로 돌아온다. 대기열과 남은 목숨은 설정 파일에 저장해 서버 재시작과 재접속 후에도 복구한다.

기본 게임 종료 방식은 공유 목숨이 0개인 상태에서 사망한 플레이어만 관전 모드로 전환하는 것이다. `/lives gameover all`을 사용하면 생존자를 포함한 모든 플레이어를 관전 모드로 전환할 수 있다.

화면 아래 Action Bar에 공유 목숨을 표시한다. 바닐라 또는 다른 플러그인의 액션바 메시지를 감지하면 기본 5초 동안 공유 목숨 표시를 멈춘다. 탑승 안내를 유발하는 `SET_PASSENGERS` 패킷도 감지한다.

## 커스텀 아이템

### 귀환 나침반

나침반을 제작대 중앙에 놓고 엔더 진주 3개와 자수정 조각 3개를 각각 한 줄로 배치한다. 두 줄은 가로 또는 세로로 놓을 수 있고, 재료 순서도 바꿀 수 있어 총 네 가지 조합이 가능하다.

가로 배치:

```text
P P P
  C
A A A
```

세로 배치:

```text
P   A
P C A
P   A
```

`P`는 엔더 진주, `A`는 자수정 조각, `C`는 나침반이다.

부활 후 우클릭하면 가장 최근 사망 위치로 이동한다. 이동에 성공했을 때만 소모된다. 사망 시 일반 인벤토리, 보조 손, 꾸러미 안에 있던 귀환 나침반은 보존되며 부활 완료 후 반환된다. 레시피 북에는 대표 조합 하나만 표시되지만 네 가지 조합을 모두 제작할 수 있다.

### 생명의 결정

황금 사과를 제작대 중앙에 놓고 나머지 8칸을 다이아몬드로 채워 제작한다. 우클릭하면 공유 목숨 1개가 추가된다. 대기자가 있으면 FIFO 순서에 따라 부활권을 먼저 배정한 뒤 아이템을 소모한다.

## 설치

### 요구 사항

- Minecraft Java Edition 26.3
- Spigot 26.3
- Java 25
- PacketEvents 2.14.0

### 설치 방법

1. [SharedLives 1.2.1 JAR](https://github.com/Dohlynx/MC_hardcore/releases/download/v1.2.1/SharedLives-1.2.1.jar)을 받는다.
2. [PacketEvents 2.14.0 Spigot 빌드](https://modrinth.com/plugin/packetevents/version/2.14.0%2Bspigot)를 받는다.
3. 두 JAR 파일을 서버의 `plugins` 폴더에 넣고 서버를 재시작한다.

PacketEvents는 SharedLives에 포함되어 있지 않으므로 별도로 설치해야 한다.

## 명령어

| 명령어 | 기능 |
|---|---|
| `/lives` | 공유 목숨과 현재 게임 종료 방식 확인 |
| `/lives set <수>` | 공유 목숨을 지정한 수로 설정 |
| `/lives add <수>` | 공유 목숨 추가 |
| `/lives remove <수>` | 공유 목숨 차감 |
| `/lives reset` | `starting-lives` 값으로 초기화 |
| `/lives reload` | 설정 파일 다시 불러오기 |
| `/lives gameover` 또는 `/lives gameover status` | 게임 종료 방식 확인 |
| `/lives gameover dead` | 사망한 플레이어만 관전 모드로 전환 |
| `/lives gameover all` | 모든 플레이어를 관전 모드로 전환 |

**권한:** 현재 `plugin.yml`에는 명령어 권한이 따로 지정되어 있지 않다. 따라서 OP가 아닌 플레이어도 목숨 설정과 변경을 포함한 모든 명령어를 사용할 수 있다. 운영진 전용으로 제한하려면 별도의 권한 설정이 필요하다.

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
```

| 설정 | 기본값 | 설명 |
|---|---:|---|
| `starting-lives` | `6` | 최초 시작 및 `/lives reset`에 사용할 목숨 수 |
| `death-cost` | `1` | 사망 시 차감할 목숨 수. `0`이면 차감하지 않는다. |
| `respawn.immediate-respawn` | `true` | 클라이언트가 정상적인 리스폰 요청을 보내도록 즉시 리스폰 규칙을 사용할지 결정한다. |
| `display.action-bar.enabled` | `true` | 공유 목숨 Action Bar 표시 여부 |
| `display.action-bar.interval-ticks` | `20` | 표시 갱신 주기. 20틱은 1초다. |
| `display.action-bar.quiet-period-ticks` | `100` | 다른 액션바 메시지를 감지한 뒤 공유 목숨 표시를 멈출 시간. 100틱은 5초다. |
| `display.action-bar.format` | `&e공유 목숨: &c%lives%` | 표시 형식. `%lives%`, `%death-cost%` 변수를 사용할 수 있다. |
| `game-over.force-all-spectators` | `false` | 목숨이 0개일 때 생존자도 관전 모드로 전환할지 결정한다. |

`config-version`과 `interval-config-version`은 플러그인이 관리한다. 기존 설정 파일에서 이전 기본값 3개 목숨과 2틱 표시 주기를 사용 중이면 각각 6개와 20틱으로 자동 변경된다. 이전 기본값과 같은 값을 직접 지정했는지는 구분할 수 없어 해당 사용자 설정도 변경될 수 있다.

`respawn.immediate-respawn`이 `true`이면 플러그인 활성화 중 각 월드의 기존 게임 규칙 값을 기억하고 즉시 리스폰을 적용한다. 플러그인을 비활성화하면 원래 값으로 복구한다.

## 빌드 및 테스트

Java 25와 Maven이 필요하다.

```bash
cd SharedLives
mvn --batch-mode clean verify
```

빌드가 완료되면 `SharedLives/target/SharedLives-1.2.1.jar`가 생성된다. GitHub Actions도 같은 명령으로 컴파일, 단위 테스트, JAR 패키징을 검증한다.
