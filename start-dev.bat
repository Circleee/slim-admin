@echo off
chcp 65001 >nul
start "SlimAdmin Server" cmd /k "cd /d %~dp0server && mvn -pl slim-bootstrap spring-boot:run"
start "SlimAdmin Web" cmd /k "cd /d %~dp0web && pnpm dev"
