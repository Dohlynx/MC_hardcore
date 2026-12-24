# SharedLives v1.2.10

## Minecraft 26.4.1 업데이트
- Spigot API 빌드 의존성을 `26.4-R0.1-SNAPSHOT`에서 `26.4.1-R0.1-SNAPSHOT`으로 갱신
- `plugin.yml`의 `api-version`을 `26.4.1`로 설정
- Spigot 26.4.1에서 안내된 enum 변경을 고려해 해당 버전 API 기준으로 전체 소스를 다시 컴파일
- NMS 및 리플렉션 사용 없이 Bukkit 공개 API와 PacketEvents API만 사용

## PacketEvents
- 정식 최신 확인 버전인 PacketEvents 2.15.1 유지
- PacketEvents 2.15.1은 Minecraft 26.4 지원을 명시
- Spigot 개발자 공지는 26.4.1이 26.4 플러그인과 완전히 호환된다고 안내

## 기존 기능
- 공유 목숨, FIFO 부활 대기열, 귀환 나침반, 생명의 결정 동작 변경 없음
- 설정 파일과 저장 데이터 형식 변경 없음

## 검증
- Java 25 / Spigot 26.4.1 API 기준 Maven `clean verify`
- 전체 단위 테스트 및 JAR 패키징
- 실제 Spigot 26.4.1 서버에서의 실시간 멀티플레이 테스트는 별도 확인 필요
