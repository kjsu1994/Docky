param(
    [string]$ComposeRoot = "C:\compose",
    [string]$LegacyJarPath = "C:\compose\backend\app.jar",
    [switch]$ConfirmLiveMutation
)

$ErrorActionPreference = "Stop"

$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$confirmEnvName = "LIVE_SECURITY_DEPLOY_CONFIRM"
$confirmEnvValue = "security-deploy"

function Assert-LiveMutationConfirmed {
    if ($ConfirmLiveMutation -or [Environment]::GetEnvironmentVariable($confirmEnvName) -eq $confirmEnvValue) {
        return
    }

    throw "Refusing to update live compose security files. Pass -ConfirmLiveMutation or set $confirmEnvName=$confirmEnvValue."
}

function Resolve-RequiredPath {
    param([string]$Path)

    if (-not (Test-Path -LiteralPath $Path)) {
        throw "Required path not found: $Path"
    }
    return (Resolve-Path -LiteralPath $Path).Path
}

function Assert-UnderRoot {
    param(
        [string]$Root,
        [string]$Path
    )

    $resolvedRoot = [System.IO.Path]::GetFullPath($Root).TrimEnd("\")
    $resolvedPath = [System.IO.Path]::GetFullPath($Path)
    $rootPrefix = $resolvedRoot + "\"
    if ($resolvedPath -ne $resolvedRoot -and -not $resolvedPath.StartsWith($rootPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to update a path outside compose root: $resolvedPath"
    }
}

function New-RandomBase64 {
    param([int]$ByteCount)

    $bytes = New-Object byte[] $ByteCount
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    }
    finally {
        $rng.Dispose()
    }
    return [Convert]::ToBase64String($bytes)
}

function New-RandomHex {
    param([int]$ByteCount)

    $bytes = New-Object byte[] $ByteCount
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    }
    finally {
        $rng.Dispose()
    }
    return ([BitConverter]::ToString($bytes)).Replace("-", "").ToLowerInvariant()
}

function Read-EnvMap {
    param([System.Collections.Generic.List[string]]$Lines)

    $map = @{}
    foreach ($line in $Lines) {
        if ($line -match '^\s*#') {
            continue
        }
        $idx = $line.IndexOf("=")
        if ($idx -gt 0) {
            $key = $line.Substring(0, $idx).Trim()
            $value = $line.Substring($idx + 1).Trim()
            $map[$key] = $value
        }
    }
    return $map
}

function Get-EnvValue {
    param(
        [hashtable]$Map,
        [string]$Key
    )

    if ($Map.ContainsKey($Key) -and -not [string]::IsNullOrWhiteSpace($Map[$Key])) {
        return $Map[$Key].Trim()
    }
    return $null
}

function Set-EnvValue {
    param(
        [System.Collections.Generic.List[string]]$Lines,
        [hashtable]$Map,
        [string]$Key,
        [string]$Value,
        [System.Collections.Generic.List[string]]$UpdatedKeys
    )

    if ([string]::IsNullOrWhiteSpace($Value)) {
        throw "Refusing to write empty env value for $Key"
    }

    $pattern = '^\s*' + [regex]::Escape($Key) + '='
    for ($i = 0; $i -lt $Lines.Count; $i++) {
        if ($Lines[$i] -match $pattern) {
            $Lines[$i] = "$Key=$Value"
            $Map[$Key] = $Value
            $UpdatedKeys.Add($Key) | Out-Null
            return
        }
    }

    $Lines.Add("$Key=$Value") | Out-Null
    $Map[$Key] = $Value
    $UpdatedKeys.Add($Key) | Out-Null
}

function Get-UsableValue {
    param([string]$Value)

    if ([string]::IsNullOrWhiteSpace($Value)) {
        return $null
    }

    $trimmed = $Value.Trim().Trim('"').Trim("'")
    if ([string]::IsNullOrWhiteSpace($trimmed)) {
        return $null
    }
    if ($trimmed.StartsWith('${')) {
        return $null
    }
    if ($trimmed -match '^local-') {
        return $null
    }
    return $trimmed
}

function Get-LegacyGoogleOAuth {
    param([string]$JarPath)

    if (-not (Test-Path -LiteralPath $JarPath)) {
        return $null
    }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $entry = $zip.Entries |
            Where-Object { $_.FullName -eq "BOOT-INF/classes/application.yml" -or $_.FullName -eq "application.yml" } |
            Select-Object -First 1
        if (-not $entry) {
            return $null
        }

        $reader = New-Object System.IO.StreamReader($entry.Open())
        try {
            $text = $reader.ReadToEnd()
        }
        finally {
            $reader.Dispose()
        }

        $match = [regex]::Match(
            $text,
            "(?ms)google:\s*\r?\n\s*clientId:\s*(?<id>[^\r\n]+)\r?\n\s*clientSecret:\s*(?<secret>[^\r\n]+)"
        )
        if (-not $match.Success) {
            return $null
        }

        $id = Get-UsableValue $match.Groups["id"].Value
        $secret = Get-UsableValue $match.Groups["secret"].Value
        if (-not $id -or -not $secret) {
            return $null
        }

        return @{
            ClientId = $id
            ClientSecret = $secret
        }
    }
    finally {
        $zip.Dispose()
    }
}

function Backup-File {
    param(
        [string]$Path,
        [string]$Stamp,
        [System.Collections.Generic.List[string]]$Backups
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        throw "Cannot back up missing file: $Path"
    }

    $backupPath = "$Path.bak-security-$Stamp"
    Copy-Item -LiteralPath $Path -Destination $backupPath -Force
    $Backups.Add($backupPath) | Out-Null
}

function Ensure-ComposeBackendEnv {
    param(
        [string]$Text,
        [string]$Key
    )

    if ($Text -match ('(?m)^\s+' + [regex]::Escape($Key) + ':\s*')) {
        return $Text
    }

    $line = '      ' + $Key + ': ${' + $Key + '}'
    return [regex]::Replace(
        $Text,
        '(?m)^(\s+SPRING_PROFILES_ACTIVE:\s+docker\s*)$',
        ('$1' + "`r`n" + $line)
    )
}

function Ensure-NginxServerHeader {
    param(
        [string]$Text,
        [string]$HeaderName,
        [string]$HeaderLine
    )

    if ($Text -match ([regex]::Escape($HeaderName))) {
        return $Text
    }

    return [regex]::Replace(
        $Text,
        '(?m)^(\s*server_name ctfmon\.shop www\.ctfmon\.shop;\s*)$',
        ('$1' + "`r`n        " + $HeaderLine),
        1
    )
}

function Set-ComposePortBinding {
    param(
        [string]$Text,
        [string]$CurrentPort,
        [string]$HardenedPort
    )

    $quotedCurrent = '"' + $CurrentPort + '"'
    $quotedHardened = '"' + $HardenedPort + '"'
    $singleCurrent = "'" + $CurrentPort + "'"
    $singleHardened = "'" + $HardenedPort + "'"

    $Text = $Text.Replace($quotedCurrent, $quotedHardened)
    $Text = $Text.Replace($singleCurrent, $singleHardened)
    $Text = $Text.Replace(" - " + $CurrentPort, " - " + $HardenedPort)
    return $Text
}

Assert-LiveMutationConfirmed

$resolvedComposeRoot = Resolve-RequiredPath $ComposeRoot
$envPath = Join-Path $resolvedComposeRoot ".env"
$composePath = Join-Path $resolvedComposeRoot "docker-compose.yml"
$nginxPath = Join-Path $resolvedComposeRoot "nginx\nginx.conf"

Assert-UnderRoot -Root $resolvedComposeRoot -Path $envPath
Assert-UnderRoot -Root $resolvedComposeRoot -Path $composePath
Assert-UnderRoot -Root $resolvedComposeRoot -Path $nginxPath

Resolve-RequiredPath $envPath | Out-Null
Resolve-RequiredPath $composePath | Out-Null
Resolve-RequiredPath $nginxPath | Out-Null

$stamp = Get-Date -Format "yyyyMMddHHmmss"
$backups = New-Object System.Collections.Generic.List[string]
Backup-File -Path $envPath -Stamp $stamp -Backups $backups
Backup-File -Path $composePath -Stamp $stamp -Backups $backups
Backup-File -Path $nginxPath -Stamp $stamp -Backups $backups

$envLines = New-Object System.Collections.Generic.List[string]
foreach ($line in [System.IO.File]::ReadAllLines($envPath)) {
    $envLines.Add($line) | Out-Null
}
$envMap = Read-EnvMap -Lines $envLines
$updatedKeys = New-Object System.Collections.Generic.List[string]

$cors = Get-EnvValue -Map $envMap -Key "APP_CORS_ALLOWED_ORIGIN_PATTERNS"
if (-not $cors -or $cors -match '\*|localhost|127\.0\.0\.1' -or -not ($cors -match '^https://')) {
    Set-EnvValue -Lines $envLines -Map $envMap -Key "APP_CORS_ALLOWED_ORIGIN_PATTERNS" -Value "https://docky.co.kr,https://www.docky.co.kr" -UpdatedKeys $updatedKeys
}

$jwt = Get-EnvValue -Map $envMap -Key "JWT_SECRET_KEY"
if (-not $jwt -or $jwt.Length -lt 44 -or $jwt -eq "local-development-jwt-secret-change-me-32bytes-minimum") {
    Set-EnvValue -Lines $envLines -Map $envMap -Key "JWT_SECRET_KEY" -Value (New-RandomBase64 64) -UpdatedKeys $updatedKeys
}

$minioUser = Get-EnvValue -Map $envMap -Key "MINIO_ROOT_USER"
if (-not $minioUser -or $minioUser -eq "admin") {
    $minioUser = "ctfmon-minio-" + (New-RandomHex 8)
    Set-EnvValue -Lines $envLines -Map $envMap -Key "MINIO_ROOT_USER" -Value $minioUser -UpdatedKeys $updatedKeys
}

$minioPassword = Get-EnvValue -Map $envMap -Key "MINIO_ROOT_PASSWORD"
if (-not $minioPassword -or $minioPassword -eq "admin1234" -or $minioPassword.Length -lt 24) {
    $minioPassword = New-RandomBase64 48
    Set-EnvValue -Lines $envLines -Map $envMap -Key "MINIO_ROOT_PASSWORD" -Value $minioPassword -UpdatedKeys $updatedKeys
}

$s3Access = Get-EnvValue -Map $envMap -Key "S3_ACCESS_KEY"
if (-not $s3Access -or $s3Access -eq "admin") {
    Set-EnvValue -Lines $envLines -Map $envMap -Key "S3_ACCESS_KEY" -Value (Get-EnvValue -Map $envMap -Key "MINIO_ROOT_USER") -UpdatedKeys $updatedKeys
}

$s3Secret = Get-EnvValue -Map $envMap -Key "S3_SECRET_KEY"
if (-not $s3Secret -or $s3Secret -eq "admin1234" -or $s3Secret.Length -lt 24) {
    Set-EnvValue -Lines $envLines -Map $envMap -Key "S3_SECRET_KEY" -Value (Get-EnvValue -Map $envMap -Key "MINIO_ROOT_PASSWORD") -UpdatedKeys $updatedKeys
}

$googleId = Get-EnvValue -Map $envMap -Key "GOOGLE_CLIENT_ID"
$googleSecret = Get-EnvValue -Map $envMap -Key "GOOGLE_CLIENT_SECRET"
if (-not $googleId) {
    $googleId = Get-UsableValue (Get-EnvValue -Map $envMap -Key "GOOGLE_OAUTH_CLIENT_ID")
}
if (-not $googleSecret) {
    $googleSecret = Get-UsableValue (Get-EnvValue -Map $envMap -Key "GOOGLE_OAUTH_CLIENT_SECRET")
}
if (-not $googleId -or -not $googleSecret) {
    $legacyGoogle = Get-LegacyGoogleOAuth -JarPath $LegacyJarPath
    if ($legacyGoogle) {
        $googleId = $legacyGoogle.ClientId
        $googleSecret = $legacyGoogle.ClientSecret
    }
}
if (-not $googleId -or -not $googleSecret) {
    throw "Google OAuth values are missing and could not be recovered from the existing jar. Add GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET manually."
}
Set-EnvValue -Lines $envLines -Map $envMap -Key "GOOGLE_CLIENT_ID" -Value $googleId -UpdatedKeys $updatedKeys
Set-EnvValue -Lines $envLines -Map $envMap -Key "GOOGLE_CLIENT_SECRET" -Value $googleSecret -UpdatedKeys $updatedKeys

$naverId = Get-EnvValue -Map $envMap -Key "NAVER_CLIENT_ID"
if (-not $naverId) {
    $naverId = Get-UsableValue (Get-EnvValue -Map $envMap -Key "NAVER_OPENAPI_CLIENT_ID")
    if ($naverId) {
        Set-EnvValue -Lines $envLines -Map $envMap -Key "NAVER_CLIENT_ID" -Value $naverId -UpdatedKeys $updatedKeys
    }
}

$naverSecret = Get-EnvValue -Map $envMap -Key "NAVER_CLIENT_SECRET"
if (-not $naverSecret) {
    $naverSecret = Get-UsableValue (Get-EnvValue -Map $envMap -Key "NAVER_OPENAPI_CLIENT_SECRET")
    if ($naverSecret) {
        Set-EnvValue -Lines $envLines -Map $envMap -Key "NAVER_CLIENT_SECRET" -Value $naverSecret -UpdatedKeys $updatedKeys
    }
}

[System.IO.File]::WriteAllLines($envPath, $envLines, $utf8NoBom)

$composeText = [System.IO.File]::ReadAllText($composePath)
$composeText = $composeText -replace 'MINIO_ROOT_USER:\s*admin\b', 'MINIO_ROOT_USER: ${MINIO_ROOT_USER}'
$composeText = $composeText -replace 'MINIO_ROOT_PASSWORD:\s*admin1234\b', 'MINIO_ROOT_PASSWORD: ${MINIO_ROOT_PASSWORD}'
foreach ($key in @(
    "APP_CORS_ALLOWED_ORIGIN_PATTERNS",
    "JWT_SECRET_KEY",
    "GOOGLE_CLIENT_ID",
    "GOOGLE_CLIENT_SECRET",
    "NAVER_CLIENT_ID",
    "NAVER_CLIENT_SECRET",
    "S3_ACCESS_KEY",
    "S3_SECRET_KEY"
)) {
    $composeText = Ensure-ComposeBackendEnv -Text $composeText -Key $key
}
foreach ($pair in @(
    @("9000:9000", "127.0.0.1:9000:9000"),
    @("9001:9001", "127.0.0.1:9001:9001"),
    @("1522:1521", "127.0.0.1:1522:1521"),
    @("6379:6379", "127.0.0.1:6379:6379"),
    @("18081:8080", "127.0.0.1:18081:8080"),
    @("18082:8080", "127.0.0.1:18082:8080")
)) {
    $composeText = Set-ComposePortBinding -Text $composeText -CurrentPort $pair[0] -HardenedPort $pair[1]
}
[System.IO.File]::WriteAllText($composePath, $composeText, $utf8NoBom)

$nginxText = [System.IO.File]::ReadAllText($nginxPath)
$nginxText = Ensure-NginxServerHeader -Text $nginxText -HeaderName "Referrer-Policy" -HeaderLine 'add_header Referrer-Policy "strict-origin-when-cross-origin" always;'
$nginxText = Ensure-NginxServerHeader -Text $nginxText -HeaderName "X-Frame-Options" -HeaderLine 'add_header X-Frame-Options "SAMEORIGIN" always;'
$nginxText = Ensure-NginxServerHeader -Text $nginxText -HeaderName "X-Content-Type-Options" -HeaderLine 'add_header X-Content-Type-Options "nosniff" always;'
$nginxText = Ensure-NginxServerHeader -Text $nginxText -HeaderName "Strict-Transport-Security" -HeaderLine 'add_header Strict-Transport-Security "max-age=15552000; includeSubDomains" always;'
[System.IO.File]::WriteAllText($nginxPath, $nginxText, $utf8NoBom)

Write-Host "Backups created:"
foreach ($backup in $backups) {
    Write-Host "  $backup"
}
Write-Host "Updated env keys:"
foreach ($key in ($updatedKeys | Sort-Object -Unique)) {
    Write-Host "  $key"
}
Write-Host "Updated docker-compose.yml: MinIO root credentials now come from .env; backend strict security env vars are passed to both slots; internal service ports are bound to localhost."
Write-Host "Updated nginx.conf: production security response headers are present."
Write-Host "No secret values were printed."
