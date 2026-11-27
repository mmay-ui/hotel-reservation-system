@echo off
cd /d "%~dp0"
java -jar HotelReservation.jar
if errorlevel 1 pause
