param(
    [string]$NginxPath = "C:\compose\nginx\nginx.conf"
)

$ErrorActionPreference = "Stop"
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)

if (-not (Test-Path -LiteralPath $NginxPath)) {
    throw "Nginx config not found: $NginxPath"
}

$resolved = (Resolve-Path -LiteralPath $NginxPath).Path
if (-not $resolved.StartsWith("C:\compose\nginx\", [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Refusing to patch nginx config outside C:\compose\nginx: $resolved"
}

$stamp = Get-Date -Format "yyyyMMddHHmmss"
$backup = "$NginxPath.bak-security-headers-$stamp"
Copy-Item -LiteralPath $NginxPath -Destination $backup -Force

$text = [System.IO.File]::ReadAllText($NginxPath)
$headers = @(
    '            add_header Strict-Transport-Security "max-age=15552000; includeSubDomains" always;',
    '            add_header X-Frame-Options "SAMEORIGIN" always;',
    '            add_header Referrer-Policy "strict-origin-when-cross-origin" always;',
    '            add_header X-Content-Type-Options "nosniff" always;'
) -join "`r`n"

function Add-LocationHeaders {
    param(
        [string]$ConfigText,
        [string]$Anchor,
        [string]$HeaderBlock
    )

    $expanded = $Anchor + "`r`n" + $HeaderBlock
    if ($ConfigText.Contains($expanded)) {
        return $ConfigText
    }
    return $ConfigText.Replace($Anchor, $expanded)
}

$text = Add-LocationHeaders -ConfigText $text `
    -Anchor '            add_header Cache-Control "no-cache, must-revalidate" always;' `
    -HeaderBlock $headers
$text = Add-LocationHeaders -ConfigText $text `
    -Anchor '            add_header Cache-Control "public, max-age=31536000, immutable" always;' `
    -HeaderBlock $headers
$text = Add-LocationHeaders -ConfigText $text `
    -Anchor '            add_header Expires "0" always;' `
    -HeaderBlock $headers

if ($text -notmatch 'add_header X-Content-Type-Options "nosniff" always;\s*# Large streaming') {
    $text = $text.Replace(
        '        add_header Referrer-Policy "strict-origin-when-cross-origin" always;',
        '        add_header Referrer-Policy "strict-origin-when-cross-origin" always;' + "`r`n" +
        '        add_header X-Content-Type-Options "nosniff" always;'
    )
}

[System.IO.File]::WriteAllText($NginxPath, $text, $utf8NoBom)

docker exec nginx nginx -t
if ($LASTEXITCODE -ne 0) {
    throw "nginx config test failed"
}

docker exec nginx nginx -s reload
if ($LASTEXITCODE -ne 0) {
    throw "nginx reload failed"
}

Write-Host "backup=$backup"
Write-Host "nginx-security-headers-updated"
