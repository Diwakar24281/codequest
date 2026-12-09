param(
    [string]$OutputDir = "$PSScriptRoot\..\backups"
)

$ErrorActionPreference = "Stop"

$DbHost = if ($env:DB_HOST) { $env:DB_HOST } else { "localhost" }
$DbPort = if ($env:DB_PORT) { $env:DB_PORT } else { "3306" }
$DbName = if ($env:DB_NAME) { $env:DB_NAME } else { "codequest" }
$DbUser = $env:DB_USERNAME
$DbPass = $env:DB_PASSWORD

if (-not $DbUser -or -not $DbPass) {
    Write-Error "DB_USERNAME and DB_PASSWORD environment variables must be set."
    exit 1
}

New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null
$Timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$BackupFile = Join-Path $OutputDir "${DbName}_${Timestamp}.sql"

$env:MYSQL_PWD = $DbPass
try {
    mysqldump -h $DbHost -P $DbPort -u $DbUser --single-transaction --routines --triggers $DbName | Out-File -FilePath $BackupFile -Encoding utf8
    if ($LASTEXITCODE -ne 0) {
        throw "mysqldump failed with exit code $LASTEXITCODE"
    }
    Write-Host "Backup created: $BackupFile"
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
