# SharedLives v1.2.8

## Minecraft 26.4 호환성 업데이트
- Spigot API 빌드 기준을 26.3에서 26.4로 갱신
- PacketEvents를 2.14.0에서 2.15.1로 갱신
- PacketEvents 2.15.1은 Minecraft 26.3과 26.4를 모두 호환 대상으로 표시
- `plugin.yml`의 `api-version`은 26.3으로 유지해 26.3 서버에서의 사용 가능성을 보존
- 플러그인 소스는 26.4 전용 Spigot API를 사용하지 않으며, 26.3·26.4 공용 JAR로 구성

## 기존 기능
- 공유 목숨, FIFO 부활 대기열, 귀환 나침반, 생명의 결정 동작은 변경하지 않음
- 기존 설정 파일과 저장 데이터 형식은 변경하지 않음

## 검증
- Java 25 / Spigot 26.4 API 기준 Maven `clean verify`
- 전체 단위 테스트 실행
- 실제 Spigot 26.3 및 26.4 서버에서의 실시간 멀티플레이 테스트는 별도 확인 필요
