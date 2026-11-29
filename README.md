# MC_hardcore

Minecraft Java Edition 26.3 / Spigot 26.3 서버 프로젝트.

## SharedLives 플러그인

서버 전체가 공유하는 목숨을 관리하는 플러그인이다. 프로젝트는 `SharedLives/` 디렉터리에 있다.

- 기본 공유 목숨: 3개
- 플레이어 사망 시 공유 목숨 1개 차감
- 목숨이 남아 있으면 플레이어 자동 부활 및 서바이벌 모드 복귀
- 목숨이 0개가 되면 온라인 플레이어를 관전 모드로 전환
- 목숨이 0개인 동안 신규 접속자도 관전 모드로 전환
- 현재 목숨은 설정 파일에 저장되어 서버 재시작 후에도 유지
- 관리자 명령어: `/lives set`, `add`, `remove`, `reset`, `reload`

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
game-over:
  force-spectator: true
```

`auto-respawn`을 `false`로 바꾸면 자동 부활을 끌 수 있다.

서버는 `server.properties`에서 `hardcore=true`로 설정한다.
