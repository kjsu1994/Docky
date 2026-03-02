$ErrorActionPreference = "Stop"

$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$serverRoot = Split-Path -Parent $scriptRoot
$dockerfile = Join-Path $serverRoot "Dockerfile.runtime"
$imageName = "ffmpeg-runtime:latest"
$outputPath = "C:\compose\backend\ffmpeg-runtime.tar"

Write-Host "[streaming] Building runtime image: $imageName"
docker build -t $imageName -f $dockerfile $serverRoot

if ($LASTEXITCODE -ne 0) {
    throw "Docker build failed."
}

$outputDir = Split-Path -Parent $outputPath
if (-not (Test-Path $outputDir)) {
    New-Item -ItemType Directory -Path $outputDir -Force | Out-Null
}

Write-Host "[streaming] Exporting runtime image to: $outputPath"
docker save -o $outputPath $imageName

if ($LASTEXITCODE -ne 0) {
    throw "Docker save failed."
}

Write-Host "[streaming] Runtime image export complete."
