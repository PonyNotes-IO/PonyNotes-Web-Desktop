@echo off
chcp 65001 >nul
setlocal

rem 建立到「小马笔记测试服」的 SSH 隧道，把测试服容器里的数据库映射到本地端口
rem   PostgreSQL  本地 15432 -> 容器 172.19.0.7:5432  （库 ponynotes）
rem   MySQL       本地 13306 -> 容器 172.19.0.10:3306 （库 ponynote）
rem 使用专用密钥免密登录：C:\Users\Administrator\.ssh\ponynotes_test

set SSHKEY=C:\Users\Administrator\.ssh\ponynotes_test
set SERVER=root@47.94.42.183

echo 建立 SSH 隧道 ...
start "ponynote-tunnel" cmd /c "ssh -N -i %SSHKEY% -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o ServerAliveInterval=30 -o ServerAliveCountMax=3 -o ExitOnForwardFailure=yes -L 15432:172.19.0.7:5432 -L 13306:172.19.0.10:3306 %SERVER%"

timeout /t 4 /nobreak >nul

echo 检查隧道端口 ...
netstat -ano | findstr ":15432" | findstr LISTENING
netstat -ano | findstr ":13306" | findstr LISTENING

echo.
echo 隧道已启动。关闭该窗口即断开隧道。
endlocal
