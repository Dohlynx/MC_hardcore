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
- 목숨 추가, 설정, 차감, 초기화 결과는 전체 채팅에 공지
- 화면 아래쪽 Action Bar에 공유 목숨을 상시 표시

## 명령어

- `/lives`: 남은 공유 목숨 확인
- `/lives set <수>`: 공유 목숨 설정
- `/lives add <수>`: 공유 목숨 추가
- `/lives remove <수>`: 공유 목숨 차감
- `/lives reset`: 초기 설정값으로 초기화
- `/lives reload`: 설정 다시 불러오기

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
    interval-ticks: 20
    format: "&e공유 목숨: &c%lives% &7| 사망 시 -%death-cost%"

game-over:
  force-spectator: true
```

- `display.action-bar.enabled`: 액션바 표시 여부
- `display.action-bar.interval-ticks`: 갱신 주기 (20틱 = 1초)
- `display.action-bar.format`: 표시 문구. `%lives%`, `%death-cost%` 변수를 사용할 수 있다.
- 액션바 문구 색상에는 `&e`, `&c`, `&7` 등의 색상 코드를 사용할 수 있다.
- `auto-respawn`을 `false`로 바꾸면 자동 부활을 끌 수 있다.

서버는 `server.properties`에서 `hardcore=true`로 설정한다.