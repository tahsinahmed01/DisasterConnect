<#
.SYNOPSIS
Creates a timestamped, gzip-compressed PostgreSQL backup for DisasterConnect.

.DESCRIPTION
Dumps the database from the running Docker Compose `db` container (or via `DATABASE_URL`
if `pg_dump` is installed locally) into `backend/backups/` and prunes backups older than
`-KeepDays` days.
#>
param(
    [string]$BackupDir = (Join-Path (Split-Path -Parent $PSScriptRoot) "backups"),
    [string]$ComposeFile = (Join-Path (Split-Path -Parent $PSScriptRoot) "docker-compose.yml"),
    [string]$DbName = $(if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "disasterconnect" }),
    [string]$DbUser = $(if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "postgres" }),
    [int]$KeepDays = 14
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null
}

$timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$sqlFile = Join-Path $BackupDir "disasterconnect_$timestamp.sql"
$gzFile = "$sqlFile.gz"

Write-Host "Creating PostgreSQL backup -> $gzFile"

try {
    $dumpLines = if ($env:DATABASE_URL) {
        & pg_dump --no-owner --no-privileges --clean --if-exists $env:DATABASE_URL
    }
    else {
        & docker compose -f $ComposeFile exec -T db pg_dump -U $DbUser -d $DbName --no-owner --no-privileges --clean --if-exists
    }

    if ($LASTEXITCODE -ne 0) {
        throw "pg_dump failed with exit code $LASTEXITCODE"
    }

    $utf8NoBom = New-Object System.Text.UTF8Encoding $false
    [System.IO.File]::WriteAllLines($sqlFile, $dumpLines, $utf8NoBom)

    $inStream = [System.IO.File]::OpenRead($sqlFile)
    try {
        $outStream = [System.IO.File]::Create($gzFile)
        try {
            $gzip = New-Object System.IO.Compression.GZipStream($outStream, [System.IO.Compression.CompressionLevel]::Optimal)
            try {
                $inStream.CopyTo($gzip)
            }
            finally {
                $gzip.Dispose()
            }
        }
        finally {
            $outStream.Dispose()
        }
    }
    finally {
        $inStream.Dispose()
    }
}
finally {
    if (Test-Path $sqlFile) {
        Remove-Item $sqlFile -Force
    }
}

$cutoff = (Get-Date).AddDays(-$KeepDays)
Get-ChildItem -Path $BackupDir -Filter "disasterconnect_*.sql.gz" |
    Where-Object { $_.LastWriteTime -lt $cutoff } |
    Remove-Item -Force

$sizeKb = [Math]::Round((Get-Item $gzFile).Length / 1KB, 2)
Write-Host "Backup completed: $gzFile ($sizeKb KB)"
