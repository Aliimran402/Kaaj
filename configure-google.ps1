param([string]$ClientJson)

$ErrorActionPreference = 'Stop'
if (-not $ClientJson) { $ClientJson = Read-Host 'Path to the downloaded Google Web application client JSON' }
$path = (Resolve-Path -LiteralPath ($ClientJson.Trim().Trim('"'))).Path
$web = (Get-Content -Raw -LiteralPath $path | ConvertFrom-Json).web
if (-not $web -or $web.client_id -notmatch '^[0-9]+(?:-[A-Za-z0-9_-]+)?\.apps\.googleusercontent\.com$' -or
    $web.client_secret -notmatch '^[A-Za-z0-9_-]+$') {
    throw 'Select the Web application OAuth client JSON downloaded from Google Auth Platform.'
}

$file = Join-Path $PSScriptRoot '.env'
$source = if (Test-Path -LiteralPath $file) { $file } else { Join-Path $PSScriptRoot '.env.example' }
$content = [IO.File]::ReadAllText($source)
foreach ($entry in @{ GOOGLE_CLIENT_ID = $web.client_id; GOOGLE_CLIENT_SECRET = $web.client_secret }.GetEnumerator()) {
    $pattern = '(?m)^' + $entry.Key + '=[^\r\n]*'
    $line = $entry.Key + '=' + $entry.Value
    if ([regex]::IsMatch($content, $pattern)) {
        $content = [regex]::Replace($content, $pattern, { param($match) $line })
    } else {
        $content = $content.TrimEnd() + [Environment]::NewLine + $line + [Environment]::NewLine
    }
}
[IO.File]::WriteAllText($file, $content, [Text.UTF8Encoding]::new($false))
Write-Host 'Google sign-in settings saved in this backend checkout. Restart the backend.'
