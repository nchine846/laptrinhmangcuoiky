@echo off
chcp 65001 > nul
cd /d "%~dp0"
start "" javaw -Dfile.encoding=UTF-8 -jar CaroClient\target\CaroClient.jar
