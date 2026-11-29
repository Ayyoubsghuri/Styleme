#!/usr/bin/env bash
# Linux / macOS: set up StyleMe Studio with OpenTryOn + FASHN VTON 1.5 in ./.venv
set -euo pipefail
cd "$(dirname "$0")"
python3 -m venv .venv
. .venv/bin/activate
pip install --upgrade pip
pip install -r requirements.txt
# PyTorch: the default wheel has CUDA on Linux. For a specific CUDA build see https://pytorch.org/get-started/locally/
pip install torch torchvision
[ -d opentryon ] || git clone --depth 1 https://github.com/tryonlabs/opentryon.git
pip install -e "./opentryon[local]"
pip install "git+https://github.com/fashn-AI/fashn-vton-1.5.git"
echo
echo "Done. Start it with:  .venv/bin/python studio.py"
