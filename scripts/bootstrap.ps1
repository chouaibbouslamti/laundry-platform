#!/usr/bin/env pwsh
<#
.SYNOPSIS
    Check the tools needed to build the Laundry Platform backend locally.

.DESCRIPTION
    Verifies the JDK, Git, Docker (engine and compose), the Maven Wrapper and
    Node.js (optional until the web apps arrive in Phase 2). Creates `.env`
    from `.env.example` when missing. With -StartInfra it also starts the
    local PostgreSQL/SeaweedFS/Mailpit containers.

.EXAMPLE
    .\scripts\bootstrap.ps1
    .\scripts\bootstrap.ps1 -StartInfra
#>
[CmdletBinding()]
param(
    [switch]$StartInfra
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$script:failed = @()

# Run a native command without letting Windows PowerShell 5.1 treat its
# stderr (java -version and docker write there) as a terminating error.
function Get-NativeOutput {
    param(
        [string]$FilePath,
        [string[]]$Arguments = @()
    )
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $lines = & $FilePath @Arguments 2>&1 | ForEach-Object { "$_" }
        $code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $old
    }
    return [pscustomobject]@{
        Lines    = @($lines)
        Text     = (@($lines) -join "`n")
        ExitCode = $code
    }
}

function Write-Check {
    param(
        [string]$Name,
        [bool]$Ok,
        [string]$Detail,
        [bool]$Required = $true
    )
    $mark = if ($Ok) { '[ OK ]' } elseif ($Required) { '[FAIL]' } else { '[WARN]' }
    Write-Host ("{0} {1,-15} {2}" -f $mark, $Name, $Detail)
    if (-not $Ok -and $Required) {
        $script:failed += $Name
    }
}

# --- JDK 25+ ---------------------------------------------------------------
if (Get-Command java -ErrorAction SilentlyContinue) {
    $javaResult = Get-NativeOutput 'java' @('-version')
    if ($javaResult.Text -match 'version "(\d+)') {
        $major = [int]$Matches[1]
        Write-Check 'JDK' ($major -ge 25) "Java $major found; need 25 or newer"
    }
    else {
        Write-Check 'JDK' $false 'could not read java -version output'
    }
}
else {
    Write-Check 'JDK' $false 'java not on PATH; install JDK 25 or newer'
}

# --- Git -------------------------------------------------------------------
if (Get-Command git -ErrorAction SilentlyContinue) {
    $gitResult = Get-NativeOutput 'git' @('--version')
    Write-Check 'Git' ($gitResult.ExitCode -eq 0) $gitResult.Text.Trim()
}
else {
    Write-Check 'Git' $false 'git not on PATH'
}

# --- Docker engine and Compose --------------------------------------------
if (Get-Command docker -ErrorAction SilentlyContinue) {
    $dockerResult = Get-NativeOutput 'docker' @('version', '--format', '{{.Server.Version}}')
    if ($dockerResult.ExitCode -eq 0 -and $dockerResult.Text.Trim()) {
        Write-Check 'Docker engine' $true "server $($dockerResult.Text.Trim())"
        $composeResult = Get-NativeOutput 'docker' @('compose', 'version', '--short')
        Write-Check 'Docker Compose' ($composeResult.ExitCode -eq 0) "plugin $($composeResult.Text.Trim())"
    }
    else {
        Write-Check 'Docker engine' $false 'docker is installed but the engine is not running; start Docker Desktop'
        Write-Check 'Docker Compose' $false 'skipped because the Docker engine is not running'
    }
}
else {
    Write-Check 'Docker engine' $false 'docker not on PATH; install Docker Desktop / Docker Engine'
    Write-Check 'Docker Compose' $false 'docker compose plugin not found'
}

# --- Maven Wrapper ---------------------------------------------------------
$mvnw = Join-Path $root 'backend\mvnw.cmd'
if (Test-Path $mvnw) {
    $mvnResult = Get-NativeOutput $mvnw @('-B', '--version')
    $mvnOk = ($mvnResult.ExitCode -eq 0) -and ($mvnResult.Text -match 'Apache Maven 3\.9\.16')
    $mvnLine = ($mvnResult.Lines | Where-Object { $_ -match 'Apache Maven' } | Select-Object -First 1)
    if (-not $mvnLine) { $mvnLine = 'backend\mvnw.cmd failed to start Maven 3.9.16' }
    Write-Check 'Maven Wrapper' $mvnOk $mvnLine.Trim()
}
else {
    Write-Check 'Maven Wrapper' $false 'backend\mvnw.cmd not found'
}

# --- Node.js (optional until Phase 2) -------------------------------------
if (Get-Command node -ErrorAction SilentlyContinue) {
    $nodeResult = Get-NativeOutput 'node' @('--version')
    Write-Check 'Node.js' ($nodeResult.ExitCode -eq 0) "$($nodeResult.Text.Trim()) (needed from Phase 2)" $false
}
else {
    Write-Check 'Node.js' $false 'not installed yet (needed from Phase 2)' $false
}

# --- Local environment file ------------------------------------------------
$envFile = Join-Path $root '.env'
if (-not (Test-Path $envFile)) {
    Copy-Item (Join-Path $root '.env.example') $envFile
    Write-Check '.env' $true 'created from .env.example'
}
else {
    Write-Check '.env' $true 'already exists (left untouched)'
}

if ($script:failed.Count -gt 0) {
    Write-Host ''
    Write-Host ("Bootstrap failed: missing or broken prerequisites: {0}" -f ($script:failed -join ', ')) -ForegroundColor Red
    exit 1
}

# --- Optional: start local infrastructure ----------------------------------
if ($StartInfra) {
    Write-Host ''
    Write-Host 'Starting local infrastructure (PostgreSQL, SeaweedFS, Mailpit)...'
    $composeResult = Get-NativeOutput 'docker' @('compose', '-f', 'infra/compose.yaml', 'up', '-d')
    Write-Host $composeResult.Text
    if ($composeResult.ExitCode -ne 0) {
        Write-Host 'docker compose failed; see the output above.' -ForegroundColor Red
        exit 1
    }
    Write-Host 'Local infrastructure started. Check it with: docker compose -f infra/compose.yaml ps'
}

Write-Host ''
Write-Host 'All required prerequisites are ready.' -ForegroundColor Green
Write-Host 'Next:'
Write-Host '  cd backend'
Write-Host '  .\mvnw.cmd -B clean verify     # formatting, static checks, tests, jar'
Write-Host '  .\mvnw.cmd -B spring-boot:run  # http://localhost:8080/actuator/health'
if (-not $StartInfra) {
    Write-Host '  .\scripts\bootstrap.ps1 -StartInfra   # or: docker compose -f infra/compose.yaml up -d'
}
