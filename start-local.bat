@echo off
chcp 65001 >nul
setlocal

set JAVA_HOME=C:\Users\Administrator\AppData\Local\Programs\Eclipse Adoptium\jdk-17.0.18.8-hotspot
set MYSQLD=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe
set PROJECT=D:\Project\PonyNotes-Web-Desktop
set TOOLS=D:\Project\.tools

echo [1/4] Starting SSH tunnel to test server (47.94.42.183) ...
echo   PostgreSQL 本地 15432 -^> 容器 172.19.0.7:5432 (库 ponynotes)
echo   MySQL      本地 13306 -^> 容器 172.19.0.10:3306 (库 ponynote)
start "ponynote-tunnel" cmd /c ""%PROJECT%\start-tunnel.bat""

rem 本地 MySQL 3307 已停用：master 已指向测试服 MySQL（经隧道 13306）。
rem 如需完全离线调试，取消下面两行注释，并把 application-druid.yml 的 master 改回 localhost:3307。
rem echo [可选] Starting local MySQL on port 3307 ...
rem start "ponynote-mysql" "%MYSQLD%" --defaults-file="%TOOLS%\mysql-ponynote.ini" --console

echo [2/4] Starting Redis on port 6379 ...
start "ponynote-redis" "%TOOLS%\redis\redis-server.exe" --port 6379

echo waiting for tunnel and redis ...
timeout /t 10 /nobreak >nul

echo [3/4] Starting backend on port 8080 ...
rem 密钥（如阿里云内容安全 AK）放未跟踪的 start-local.secrets.bat，不提交仓库
if exist "%PROJECT%\start-local.secrets.bat" (call "%PROJECT%\start-local.secrets.bat") else (echo   [warn] 未找到 start-local.secrets.bat，内容审核将降级为本地关键词模拟)
start "ponynote-backend" cmd /c ""%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 -jar "%PROJECT%\ruoyi-admin\target\ruoyi-admin.jar""

echo [4/4] Starting admin UI on port 8081 ...
start "ponynote-ui" cmd /c "cd /d %PROJECT%\ruoyi-ui && set NODE_OPTIONS=--openssl-legacy-provider && npx vue-cli-service serve --port 8081"

echo.
echo All services launched. Open http://localhost:8081 (login: admin / admin123)
echo 注意：主库(MySQL 13306)与从库(PostgreSQL 15432)都在测试服，隧道窗口必须保持运行。
endlocal
