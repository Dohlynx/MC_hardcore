# MC_hardcore

Minecraft Java Edition 26.3 / Spigot 26.3 서버 프로젝트.

## SharedLives 플러그인

서버 전체가 공유하는 목숨을 관리하는 플러그인이다. 프로젝트는 `SharedLives/` 디렉터리에 있다.

- 기본 공유 목숨: 3개
- 플레이어 사망 시 공유 목숨 차감
- 목숨이 남아 있으면 플레이어 자동 부활
- 목숨이 0개가 되면 온라인 플레이어를 관전 모드로 전환
- 목숨이 0개인 동안 신규 접속자도 관전 모드로 전환
- 현재 목숨은 설정 파일에 저장되어 서버 재시작 후에도 유지
- 모든 플레이어가 OP 없이 `/lives` 명령어 사용 가능
- 목숨 추가, 설정, 차감, 초기화 및 설정 다시 불러오기 결과는 전체 채팅에 공지
- 명령어 공지에는 실행한 플레이어 이름을 표시하지 않으며, `-습니다` 형식으로 안내
- 화면 아래쪽 Action Bar에 공유 목숨만 상시 표시
- PacketEvents로 `ACTION_BAR` 패킷과 `SYSTEM_CHAT_MESSAGE (overlay=true)` 패킷을 모두 감지
- 원본 패킷은 취소하거나 변경하지 않으며, 마지막 원본 패킷 이후 5초 동안 공유 목숨 표시를 중단
- 공유 목숨 표시 갱신 주기는 기본 2틱(0.1초)으로 설정해 대기 종료 후 표시 지연을 줄임

## 필수 플러그인

SharedLives의 원본 Action Bar 감지를 위해 PacketEvents 2.14.0 이상이 필요하다. Spigot 26.3 지원이 포함된 2.14.0을 사용한다.

1. [PacketEvents 2.14.0+Spigot 다운로드](https://modrinth.com/plugin/packetevents/version/2.14.0%2Bspigot)
2. 다운로드한 PacketEvents JAR와 SharedLives JAR를 모두 서버의 `plugins` 폴더에 넣는다.
3. 서버를 재시작한다.

PacketEvents는 별도 플러그인으로 설치한다. SharedLives JAR에 중복 포함하지 않는다.

## 명령어

- `/lives`: 남은 공유 목숨 확인
- `/lives set <수>`: 공유 목숨 설정
- `/lives add <수>`: 공유 목숨 추가
- `/lives remove <수>`: 공유 목숨 차감
- `/lives reset`: 초기 설정값으로 초기화
- `/lives reload`: 설정 다시 불러오기

## 전체 공지 예시

- `[공유 목숨] 공유 목숨 2개를 추가했습니다. (3 → 5)`
- `[공유 목숨] 공유 목숨을 5개로 설정했습니다. (3 → 5)`
- `[공유 목숨] 공유 목숨 1개를 차감했습니다. (3 → 2)`
- `[공유 목숨] 공유 목숨을 초기화했습니다. (2 → 3)`

## 빌드

Java 25와 Maven이 필요하다.

```bash
cd SharedLives
mvn clean package
```

생성 파일: `SharedLives/target/SharedLives-1.0.0.jar`

## 설정

`plugins/SharedLives/config.yml`:

```yaml
starting-lives: 3
death-cost: 1
auto-respawn: true

display:
  action-bar:
    enabled: true
    interval-ticks: 2
    quiet-period-ticks: 100
    format: "&e공유 목숨: &c%lives%"

game-over:
  force-spectator: true
```

- `display.action-bar.enabled`: 액션바 표시 여부
- `display.action-bar.interval-ticks`: 공유 목숨 표시 갱신 주기 (기본 2틱 = 0.1초)
- `display.action-bar.quiet-period-ticks`: 원본 액션바가 마지막으로 전송된 뒤 공유 목숨 표시를 재개하기까지의 대기 시간. 기본 100틱(5초)
- `display.action-bar.format`: 표시 문구. `%lives%` 변수를 사용할 수 있다.
- 액션바 문구 색상에는 `&e`, `&c`, `&7` 등의 색상 코드를 사용할 수 있다.
- `auto-respawn`을 `false`로 바꾸면 자동 부활을 끌 수 있다.

서버는 `server.properties`에서 `hardcore=true`로 설정한다.