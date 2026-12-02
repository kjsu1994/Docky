# Docky Local GPU Image Server (RTX 5060 / CUDA 12.8)
$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$venvPython = Join-Path $scriptDir ".venv\Scripts\python.exe"
if (-not (Test-Path $venvPython)) {
  throw "Virtualenv not found at $venvPython. Create it first."
}
$env:HF_HUB_DISABLE_XET = "1"
$env:DOCKY_IMAGE_PORT = "7865"
$env:DOCKY_IMAGE_STEPS = "4"
$env:DOCKY_IMAGE_WIDTH = "512"
$env:DOCKY_IMAGE_HEIGHT = "384"
& $venvPython (Join-Path $scriptDir "server.py")
