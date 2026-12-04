@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Shyraq - библиотека на Java
where java >nul 2>nul
if errorlevel 1 (
  echo.
  echo  Java не найдена. Установите Java 17 или новее:
  echo  https://adoptium.net  ^(кнопка "Latest LTS Release"^)
  echo  После установки снова запустите run.bat
  echo.
  start https://adoptium.net
  pause
  exit /b 1
)
echo  Собираю программу из частей...
copy /b /y lib\shyraq.jar.part0+lib\shyraq.jar.part1+lib\shyraq.jar.part2 shyraq.jar >nul
if errorlevel 1 (
  echo  Не получилось: наверное, Шырақ уже запущен. Закройте старое чёрное окно и запустите run.bat снова.
  pause
  exit /b 1
)
echo.
echo  Запускаю Шырақ... Сайт откроется в браузере через несколько секунд.
echo  Сайт:    http://localhost:8080
echo  Админка: http://localhost:8080/admin.html  (admin@shyraq.kz / admin123)
echo  Чтобы остановить сервер, закройте это окно.
echo.
start "" cmd /c "timeout /t 12 >nul & start http://localhost:8080"
java -jar shyraq.jar
pause
