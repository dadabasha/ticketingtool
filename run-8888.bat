@echo off
cd /d "%~dp0"
"C:\Program Files\Java\jdk-17.0.5\bin\java.exe" -jar target\hrm-0.0.1-SNAPSHOT.jar --server.port=8888
