@echo off
cd /d "%~dp0..\.."
python -m tools.pc_clipper.lan_server
if errorlevel 1 (
    echo Failed to start Zval PC Clipper. Please check Python installation.
    pause
)
