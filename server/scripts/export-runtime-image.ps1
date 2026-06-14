param(
    [string]$OutputPath = "C:\compose\backend\ffmpeg-runtime.tar",
    [switch]$ConfirmLiveMutation
)

$ErrorActionPreference = "Stop"
$confirmEnvName = "LIVE_RUNTIME_IMAGE_EXPORT_CONFIRM"
$confirmEnvValue = "runtime-image-export"

function Assert-LiveMutationConfirmed {
    if ($ConfirmLiveMutation -or [Environment]::GetEnvironmentVariable($confirmEnvName) -eq $confirmEnvValue) {
        return
    }

    throw "Refusing to build/export runtime image for live deployment. Pass -ConfirmLiveMutation or set $confirmEnvName=$confirmEnvValue."
}

Assert-LiveMutationConfirmed

$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$serverRoot = Split-Path -Parent $scriptRoot
$dockerfile = Join-Path $serverRoot "Dockerfile.runtime"
$imageName = "ffmpeg-runtime:latest"
$outputPath = $OutputPath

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
