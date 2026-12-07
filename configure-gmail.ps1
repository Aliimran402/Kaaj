# Configure the Spring Boot Gmail sender in this checkout's ignored .env file.
$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
$template = Join-Path $PSScriptRoot '.env.example'
$sender = (Read-Host 'Gmail sender address').Trim()
$address = [System.Net.Mail.MailAddress]::new($sender)
if ($address.Address -cne $sender -or $sender -notmatch '^[^\s=#]+@[^\s=#]+$') {
    throw 'Enter only the sender email address.'
}

$password = Read-Host 'Google App Password (16 characters, input hidden)' -AsSecureString
try {
    $appPassword = ([System.Net.NetworkCredential]::new('', $password)).Password.Replace(' ', '')
    if ($appPassword -notmatch '^[A-Za-z0-9]{16}$') { throw 'Enter the 16-character App Password from Google.' }

    $existing = Test-Path -LiteralPath $envFile
    $source = if ($existing) { $envFile } else { $template }
    $contents = [IO.File]::ReadAllText($source)
    $values = [ordered]@{ MAIL_USERNAME = $sender; MAIL_APP_PASSWORD = $appPassword; KAAJ_DEV_MAIL_LOG_ONLY = 'false' }
    $key = [regex]::Match($contents, '(?m)^KAAJ_CODE_SECRET=([^\r\n]*)')
    if (!$key.Success -or $key.Groups[1].Value.Trim().Length -lt 16 -or $key.Groups[1].Value.Trim() -eq 'change-me-to-16-or-more-random-characters') {
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $values.KAAJ_CODE_SECRET = [Convert]::ToBase64String($bytes)
    }
    foreach ($entry in $values.GetEnumerator()) {
        $pattern = '(?m)^' + $entry.Key + '=[^\r\n]*'
        $line = $entry.Key + '=' + $entry.Value
        if ([regex]::IsMatch($contents, $pattern)) {
            $contents = [regex]::Replace($contents, $pattern, { param($match) $line })
        } else {
            $contents = $contents.TrimEnd() + [Environment]::NewLine + $line + [Environment]::NewLine
        }
    }
    [IO.File]::WriteAllText($envFile, $contents, [Text.UTF8Encoding]::new($false))
    if (!$existing) { Write-Host 'Created .env from .env.example. Set its database settings for this checkout.' }
    Write-Host 'Gmail settings saved. Restart the backend to use them.'
} finally {
    $password.Dispose()
    Remove-Variable appPassword,contents,values,line,entry -ErrorAction SilentlyContinue
}
