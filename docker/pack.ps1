<#
.SYNOPSIS
    Build SlimAdmin server/web locally and stage artifacts into docker/ for upload.
.EXAMPLE
    .\docker\pack.ps1
    .\docker\pack.ps1 -OnlyServer
    .\docker\pack.ps1 -OnlyWeb
    .\docker\pack.ps1 -SkipBuild
    .\docker\pack.ps1 -RunTests
#>
param(
    [switch]$OnlyServer,
    [switch]$OnlyWeb,
    [switch]$SkipBuild,
    [switch]$RunTests
)

$ErrorActionPreference = 'Stop'

if ($OnlyServer -and $OnlyWeb) {
    throw 'Cannot specify both -OnlyServer and -OnlyWeb.'
}

$DockerDir = $PSScriptRoot
$RootDir   = Split-Path -Parent $DockerDir
$ServerDir = Join-Path $RootDir 'server'
$WebDir    = Join-Path $RootDir 'web'

$DoServer = -not $OnlyWeb
$DoWeb    = -not $OnlyServer

if ($DoServer) {
    if (-not $SkipBuild) {
        Write-Host '==> Building backend (server)...' -ForegroundColor Cyan
        Push-Location $ServerDir
        try {
            if ($RunTests) {
                mvn clean install
            } else {
                mvn clean package -DskipTests
            }
            if ($LASTEXITCODE -ne 0) {
                throw "Maven build failed with exit code $LASTEXITCODE"
            }
        } finally {
            Pop-Location
        }
    }

    $TargetDir = Join-Path $ServerDir 'slim-bootstrap\target'
    $JarFile = Get-ChildItem -Path (Join-Path $TargetDir 'slim-bootstrap-*.jar') -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike '*.original' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1

    if (-not $JarFile) {
        throw "Backend JAR not found in $TargetDir. Run without -SkipBuild first."
    }

    $DestJar = Join-Path $DockerDir 'server\app.jar'
    Copy-Item -LiteralPath $JarFile.FullName -Destination $DestJar -Force
    $JarSizeMB = [math]::Round($JarFile.Length / 1MB, 2)
    Write-Host "    Staged backend JAR -> docker/server/app.jar ($JarSizeMB MB)" -ForegroundColor Green
}

if ($DoWeb) {
    if (-not $SkipBuild) {
        Write-Host '==> Building frontend (web)...' -ForegroundColor Cyan
        Push-Location $WebDir
        try {
            pnpm build
            if ($LASTEXITCODE -ne 0) {
                throw "Frontend build failed with exit code $LASTEXITCODE"
            }
        } finally {
            Pop-Location
        }
    }

    $SrcDist = Join-Path $WebDir 'dist'
    if (-not (Test-Path -LiteralPath (Join-Path $SrcDist 'index.html'))) {
        throw "Frontend dist not found in $SrcDist. Run without -SkipBuild first."
    }

    $DestDist = Join-Path $DockerDir 'web\dist'
    if (Test-Path -LiteralPath $DestDist) {
        Remove-Item -LiteralPath $DestDist -Recurse -Force
    }
    New-Item -ItemType Directory -Path $DestDist -Force | Out-Null
    Copy-Item -Path (Join-Path $SrcDist '*') -Destination $DestDist -Recurse -Force

    $DistBytes = (Get-ChildItem -LiteralPath $DestDist -Recurse -File | Measure-Object -Property Length -Sum).Sum
    $DistSizeMB = [math]::Round($DistBytes / 1MB, 2)
    Write-Host "    Staged frontend dist -> docker/web/dist ($DistSizeMB MB)" -ForegroundColor Green
}

Write-Host ''
Write-Host 'Done! Ready to upload docker/ artifacts to your server:' -ForegroundColor Yellow
Write-Host '  1) First deploy : upload docker/ -> copy .env.example to .env -> docker compose up -d --build'
Write-Host '  2) Backend only : upload docker/server/app.jar -> docker compose up -d --build slim-server'
Write-Host '  3) Frontend only: upload docker/web/dist -> docker compose up -d --build slim-web'
