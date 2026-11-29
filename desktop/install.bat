@echo off
rem Windows: set up StyleMe Studio with OpenTryOn + FASHN VTON 1.5 in .venv (needs Python 3.10+ and Git)
cd /d "%~dp0"
py -3 -m venv .venv || goto :error
call .venv\Scripts\activate.bat
python -m pip install --upgrade pip
pip install -r requirements.txt || goto :error
rem PyTorch with CUDA 12.4 for NVIDIA GPUs (see https://pytorch.org/get-started/locally/ for others)
pip install torch torchvision --index-url https://download.pytorch.org/whl/cu124 || goto :error
if not exist opentryon git clone --depth 1 https://github.com/tryonlabs/opentryon.git
pip install -e "./opentryon[local]" || goto :error
pip install "git+https://github.com/fashn-AI/fashn-vton-1.5.git" || goto :error
echo.
echo Done. Start it with:  start-studio.bat
goto :eof
:error
echo Setup failed. See the messages above.
exit /b 1
