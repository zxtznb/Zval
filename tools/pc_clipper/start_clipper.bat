@echo off
cd /d "%~dp0"
python "%~dp0lan_server.py"
if errorlevel 1 (
    echo Failed to start Zval PC Clipper. Please check Python installation.
    pause
)
