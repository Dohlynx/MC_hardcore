# MC_hardcore

Minecraft Java Edition 26.3 / Spigot 26.3 서버 프로젝트다. 이 저장소의 주요 플러그인은 서버 전체가 목숨을 공유하는 **SharedLives**다.

- 현재 공개 버전: **SharedLives 1.2.0**
- [최신 릴리스 다운로드](https://github.com/Dohlynx/MC_hardcore/releases/tag/v1.2.0)
- [변경 이력](SharedLives/CHANGELOG.md)

## SharedLives

모든 플레이어가 하나의 목숨 수를 공유한다. 플레이어가 사망하면 설정된 수만큼 목숨이 차감되고, 남은 목숨은 사망 대기자에게 사망 순서대로 배정된다.

### 주요 기능

- 기본 공유 목숨은 6개이며, 사망할 때 기본 1개를 차감한다.
- 부활권은 FIFO 대기열에 따라 먼저 사망한 플레이어부터 배정한다. 배정된 목숨은 예약되므로 다른 사망자가 가져가지 않는다.
- 부활권을 받은 플레이어는 리스폰 후 관전 모드에서 3초 카운트다운을 진행하고, 저장된 부활 위치로 이동한 뒤 서바이벌 모드로 돌아온다.
- 부활 대기열, 부활권 배정 상태, 부활 위치, 남은 목숨은 설정 파일에 저장한다. 서버 재시작이나 플레이어 재접속 후에도 대기 상태를 복구한다.
- 기본 게임 종료 방식은 목숨이 0개가 된 뒤 사망한 플레이어만 관전 모드로 전환하는 것이다. 선택 설정을 사용하면 모든 플레이어를 관전 모드로 전환할 수 있다.
- 화면 아래 Action Bar에는 공유 목숨을 표시한다. 다른 플러그인이나 바닐라의 액션바 메시지가 표시되면 마지막 감지 시점부터 기본 5초 동안 공유 목숨 표시를 멈춘다.
- 원본 액션바 패킷뿐 아니라 보트 등 탑승 안내를 발생시키는 `SET_PASSENGERS` 패킷도 감지한다.
- 귀환 나침반과 생명의 결정을 제작할 수 있다.

### 커스텀 아이템

**귀환 나침반**

나침반을 제작대 중앙에 놓고 엔더 진주 3개와 자수정 조각 3개를 각각 한 줄로 배치한다. 재료 줄은 가로 또는 세로로 놓을 수 있으며 위아래·좌우 순서도 바꿀 수 있다. 총 4가지 배치가 가능하다.

가로 배치 예시:

```text
P P P
  C
A A A
```

세로 배치 예시:

```text
P   A
P C A
P   A
```

`P`는 엔더 진주, `A`는 자수정 조각, `C`는 나침반이다.

- 우클릭하면 가장 최근 사망 위치로 이동한다.
- 이동에 성공한 경우에만 아이템 1개를 소모한다.
- 사망할 때 일반 인벤토리, 보조 손, 꾸러미 안에 있는 귀환 나침반을 보존한다. 부활이 끝나면 돌려준다.
- 레시피 북에는 대표 배치 하나만 표시하지만 네 가지 배치 모두 제작할 수 있다.

**생명의 결정**

황금 사과를 제작대 중앙에 놓고 나머지 8칸을 다이아몬드로 채워 제작한다. 우클릭하면 공유 목숨 1개가 추가된다. 대기자가 있으면 기존 FIFO 규칙에 따라 부활권을 먼저 배정하고, 아이템 1개를 소모한다.

## 설치

### 요구 사항

- Minecraft Java Edition 26.3
- Spigot 26.3
- PacketEvents **2.14.0**
- 서버에서 사용할 SharedLives JAR

SharedLives는 PacketEvents를 필수 의존성으로 사용한다. PacketEvents를 별도 플러그인으로 설치해야 한다.

### 설치 순서

1. [SharedLives v1.2.0 릴리스](https://github.com/Dohlynx/MC_hardcore/releases/tag/v1.2.0)에서 `SharedLives-1.2.0.jar`를 받는다.
2. [PacketEvents 2.14.0 Spigot 빌드](https://modrinth.com/plugin/packetevents/version/2.14.0%2Bspigot)를 받는다.
3. 두 JAR 파일을 서버의 `plugins` 폴더에 넣는다.
4. 서버를 재시작한다.

PacketEvents는 SharedLives JAR에 포함되어 있지 않다. 두 플러그인을 각각 설치해야 한다.

## 명령어

| 명령어 | 기능 |
|---|---|
| `/lives` | 현재 공유 목숨과 설정 상태 확인 |
| `/lives set <수>` | 공유 목숨을 지정한 수로 설정 |
| `/lives add <수>` | 공유 목숨 추가 |
| `/lives remove <수>` | 공유 목숨 차감 |
| `/lives reset` | `starting-lives`에 지정한 기본 수로 초기화 |
| `/lives reload` | 설정 파일 다시 불러오기 |
| `/lives gameover` | 목숨이 0개일 때의 관전 방식 확인 |
| `/lives gameover status` | 관전 방식 확인 |
| `/lives gameover dead` | 사망자만 관전하도록 변경 |
| `/lives gameover all` | 모든 플레이어를 관전하도록 변경 |

**권한 참고:** 현재 `plugin.yml`에는 별도 명령어 권한 노드가 없다. 따라서 OP가 아닌 플레이어도 위 명령어를 사용할 수 있으며, `set`, `add`, `remove`, `reset`, `reload`, `gameover`도 제한되지 않는다. 명령어를 운영진 전용으로 제한하려면 별도 권한 설정이 필요하다.

## 설정

첫 실행 후 `plugins/SharedLives/config.yml`이 생성된다. 주요 설정은 다음과 같다.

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
| `starting-lives` | `6` | 최초 설치 및 `/lives reset`에 사용할 목숨 수 |
| `death-cost` | `1` | 사망할 때 차감할 목숨 수. `0`이면 차감하지 않는다. |
| `respawn.immediate-respawn` | `true` | 클라이언트가 정상적인 리스폰 요청을 보내도록 즉시 리스폰 게임 규칙을 사용할지 결정한다. |
| `display.action-bar.enabled` | `true` | 공유 목숨 Action Bar 표시 여부 |
| `display.action-bar.interval-ticks` | `20` | 반복 표시 주기. 20틱은 1초다. |
| `display.action-bar.quiet-period-ticks` | `100` | 원본 액션바가 마지막으로 감지된 뒤 공유 목숨 표시를 멈출 시간. 100틱은 5초다. |
| `display.action-bar.format` | `&e공유 목숨: &c%lives%` | 액션바 문구. `%lives%`와 `%death-cost%` 변수를 사용할 수 있다. |
| `game-over.force-all-spectators` | `false` | 목숨이 0개일 때 생존자를 포함한 모든 플레이어를 관전 모드로 전환할지 결정한다. |

- `config-version`과 `interval-config-version`은 플러그인이 관리하는 값이다. 직접 수정하지 않는 것을 권장한다.
- 이전 설정 파일에서 시작 목숨이 구버전 기본값 3개로 남아 있고 설정 버전이 낮으면 6개로 자동 변경한다. 단, 이전 기본값과 같은 숫자 3을 직접 지정했는지는 구분할 수 없으므로 그 값도 변경될 수 있다.
- 이전 설정 파일에서 액션바 주기가 구버전 기본값 2틱으로 남아 있고 설정 버전이 낮으면 20틱으로 변경한다. 직접 2틱으로 지정한 경우도 구분할 수 없어 함께 변경된다.
- `respawn.immediate-respawn`이 `true`이면 플러그인이 각 월드의 기존 값을 기억한 뒤 활성화한다. 플러그인을 비활성화하면 원래 값으로 복구한다. `false`이면 게임 규칙을 강제로 변경하지 않으며 플레이어가 사망 화면에서 직접 리스폰해야 한다.
- `game-over.force-all-spectators`가 `false`이면 공유 목숨이 0개인 상태에서 사망한 플레이어만 관전 모드가 된다. `true`이면 생존 중인 플레이어도 관전 모드로 전환된다. `/lives gameover dead`와 `/lives gameover all` 명령어로 게임 중에도 변경할 수 있다.

## 빌드 및 테스트

빌드에는 Java 25와 Maven이 필요하다.

```bash
cd SharedLives
mvn --batch-mode clean verify
```

성공하면 `SharedLives/target/SharedLives-1.2.0.jar`가 생성된다. `clean verify`는 컴파일, 단위 테스트, JAR 패키징을 수행한다.

GitHub Actions에서도 같은 명령으로 검증한다. v1.2.0 기준 단위 테스트 24개가 통과했다.

## 프로젝트 구성

- `SharedLives/src/main/java`: 플러그인 코드
- `SharedLives/src/main/resources`: `plugin.yml`과 기본 설정
- `SharedLives/src/test/java`: 단위 테스트
- `SharedLives/CHANGELOG.md`: 버전별 변경 이력
- `SharedLives/RELEASE_NOTES.md`: 최신 릴리스 설명
- `.github/workflows`: 빌드 및 릴리스 자동화
