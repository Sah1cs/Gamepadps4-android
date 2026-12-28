@echo off
:: PS4 Gamepad PC Receiver — Windows launcher
:: Requires Python installed and added to PATH.
:: Runs in stdout mode (no virtual gamepad on Windows). Pipe into DS4Windows/vJoy.

cd /d "%~dp0"
echo [receiver] Starting PS4 Gamepad receiver (TCP port 5000)...
echo [receiver] Make sure your phone is on the same Wi-Fi network.
echo [receiver] Connect the app to your PC's local IP:5000
echo.
python ds4_receiver.py
pause
