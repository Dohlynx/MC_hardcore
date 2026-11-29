# MC_hardcore

Minecraft Java Edition 26.3 / Spigot 26.3 서버 프로젝트.

## SharedLives 플러그인

서버 전체가 공유하는 목숨을 관리하는 플러그인이다. 프로젝트는 `SharedLives/` 디렉터리에 있다.

- 기본 공유 목숨: 3개
- 플레이어 사망 시 공유 목숨 차감
- 하드코어 모드를 유지하며, 사망 후 해당 플레이어에게만 3초 카운트다운을 표시한 뒤 유효한 부활 지점으로 이동해 서바이벌 모드로 전환
- 기본 설정에서는 공유 목숨이 0개가 된 뒤 사망한 플레이어만 관전 모드로 전환
- 관전 모드에서는 부활 대기 중에도 자유롭게 이동 가능
- 목숨이 추가되면 대기열에서 먼저 사망한 플레이어부터 목숨을 배정받고 부활
- 선택 설정으로 목숨이 0개일 때 생존자를 포함한 모든 접속자와 이후 접속자를 관전 모드로 전환 가능
- 부활 대기자의 UUID, 순서, 부활권 배정 상태 및 계산된 부활 위치를 저장해 서버 재시작 후에도 복구
- 현재 목숨은 설정 파일에 저장되어 서버 재시작 후에도 유지
- 모든 플레이어가 OP 없이 `/lives` 명령어 사용 가능
- 목숨 추가, 설정, 차감, 초기화 및 설정 다시 불러오기 결과는 전체 채팅에 공지
- 명령어 공지에는 실행한 플레이어 이름을 표시하지 않으며, `-됐습니다` 형식으로 안내
- 부활 카운트다운은 해당 플레이어에게만 `3초 후 부활합니다`, `2초 후 부활합니다`, `1초 후 부활합니다`를 1초 간격으로 전송
- 카운트다운이 끝나면 사망 화면에 있는 플레이어는 서버가 부활시키고, 이미 관전 중인 플레이어는 관전 카메라 위치가 아닌 유효한 개인 부활 지점으로 이동
- 침대·리스폰 앵커가 없으면 바닐라가 실제로 계산한 월드 스폰 및 `respawn_radius` 위치를 저장해 사용한 뒤 서바이벌 모드로 전환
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
- `/lives gameover`: 현재 목숨 0개일 때의 관전 방식 확인
- `/lives gameover dead`: 사망한 플레이어만 관전 모드로 전환 (기본값)
- `/lives gameover all`: 목숨 0개일 때 모든 플레이어를 관전 모드로 전환

## 전체 공지 예시

- `[공유 목숨] 공유 목숨 2개가 추가됐습니다. (3 → 5)`
- `[공유 목숨] 공유 목숨이 5개로 설정됐습니다. (3 → 5)`
- `[공유 목숨] 공유 목숨 1개가 차감됐습니다. (3 → 2)`
- `[공유 목숨] 공유 목숨이 초기화됐습니다. (2 → 3)`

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

display:
  action-bar:
    enabled: true
    interval-ticks: 2
    quiet-period-ticks: 100
    format: "&e공유 목숨: &c%lives%"

game-over:
  force-all-spectators: false
```

- `display.action-bar.enabled`: 액션바 표시 여부
- `display.action-bar.interval-ticks`: 공유 목숨 표시 갱신 주기 (기본 2틱 = 0.1초)
- `display.action-bar.quiet-period-ticks`: 원본 액션바가 마지막으로 전송된 뒤 공유 목숨 표시를 재개하기까지의 대기 시간. 기본 100틱(5초)
- `display.action-bar.format`: 표시 문구. `%lives%` 변수를 사용할 수 있다.
- 액션바 문구 색상에는 `&e`, `&c`, `&7` 등의 색상 코드를 사용할 수 있다.
하드코어 모드는 `hardcore=true`로 유지한다. 사망 후 공유 목숨이 남아 부활권이 확보되면 해당 플레이어를 즉시 관전 모드로 전환하고, 본인에게만 `3초 후 부활합니다`, `2초 후 부활합니다`, `1초 후 부활합니다` 메시지를 1초 간격으로 보낸다. 이 3초 동안 관전자는 자유롭게 날아다니고 블록을 통과할 수 있다. 3초가 지나면 저장된 부활 위치로 이동한 뒤 서바이벌 모드로 전환한다.

침대나 리스폰 앵커를 지정했다면 바닐라가 계산한 개인 부활 위치를 사용한다. 개인 부활 지점이 없다면 죽은 위치가 아니라 월드 스폰을 중심으로 `respawn_radius` 규칙에 따라 바닐라가 계산한 위치를 사용한다. 플러그인은 `PlayerRespawnEvent`에서 이 최종 위치를 저장해 관전 중 이동한 위치로 잘못 부활하지 않도록 한다.

기본값에서는 공유 목숨이 0개가 된 뒤 사망한 사람만 관전 모드가 된다. 이때도 관전자는 이동할 수 있으며, 이후 목숨이 추가되면 먼저 사망한 사람부터 부활권을 배정받는다. 예를 들어 대기자가 2명일 때 `/lives add 1`을 실행하면 먼저 죽은 1명만 부활 카운트다운을 시작한다. `/lives add 2`라면 두 명 모두 시작한다. 부활권은 카운트다운을 시작할 때 예약되므로 그 사이 다른 사망이 해당 목숨을 가져갈 수 없다.

전체 관전 방식은 `/lives gameover all`로 켤 수 있다. 이 설정에서는 목숨이 0개일 때 생존 중인 플레이어도 관전 모드로 전환된다. 기본 방식으로 되돌리려면 `/lives gameover dead`를 사용한다. 현재 설정은 `/lives gameover status` 또는 `/lives`로 확인한다. 전체 관전 모드에서 살아 있던 플레이어는 전환 당시 위치를 저장했다가 부활할 때 그 위치로 돌아간다.

부활 대기열의 순서, 부활권 배정 상태 및 위치는 `config.yml`에 저장되어 서버 재시작 후에도 유지된다. 접속하지 않은 대기자는 재접속 시 부활 카운트다운을 이어서 받는다. `/gamerule doImmediateRespawn false`로 설정해 하드코어 사망 화면을 생략하지 않게 한다.