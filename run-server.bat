@echo off
chcp 65001 > nul
title Caro Game Server
cd /d "%~dp0"
java -Dfile.encoding=UTF-8 -jar CaroServer\target\CaroServer.jar
pause
