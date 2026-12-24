@echo off
where mvn >nul 2>nul
if errorlevel 1 (
    echo Maven이 설치되어 있지 않습니다. Maven을 설치한 뒤 다시 실행하세요.
    pause
    exit /b 1
)
mvn --batch-mode clean verify
if errorlevel 1 (
    echo 빌드에 실패했습니다. Java 25와 인터넷 연결을 확인하세요.
    pause
    exit /b 1
)
echo.
echo 빌드 완료: target\SharedLives-1.2.10.jar
pause