<#
.SYNOPSIS
    拾光集（Smart-Scheduling）一键全端打包脚本
.DESCRIPTION
    依次构建：
    1) Spring Boot 后端 JAR（backend/target/smart-schedule-server-1.0.0.jar）
    2) Web 管理后台静态包（admin-web/dist）
    3) APP H5 演示包（app/dist/build/h5）
    4) Android App uni-app 资源包（app/dist/build/app 与 release/smart-schedule-app.wgt）
    所有交付物汇总到 release/ 目录，便于直接部署或导入 HBuilderX 云打包/离线打包。
#>
param(
    [switch]$SkipBackend,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$MavenBin = "",
    [string]$H5Base = "/"
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$Root = Split-Path -Parent $PSScriptRoot
$ReleaseDir = Join-Path $Root "release"

function Pack-DirToZip {
    param([string]$SourceDir, [string]$OutFile)
    if (Test-Path $OutFile) { Remove-Item $OutFile -Force }
    $fullRoot = (Resolve-Path $SourceDir).Path.TrimEnd('\', '/')
    $archive = [System.IO.Compression.ZipFile]::Open($OutFile, [System.IO.Compression.ZipArchiveMode]::Create)
    try {
        Get-ChildItem -Path $fullRoot -Recurse -File | ForEach-Object {
            $rel = $_.FullName.Substring($fullRoot.Length + 1).Replace('\', '/')
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $archive, $_.FullName, $rel, [System.IO.Compression.CompressionLevel]::Optimal
            ) | Out-Null
        }
    } finally {
        $archive.Dispose()
    }
}

if (-not $JavaHome -or -not (Test-Path (Join-Path $JavaHome "bin\java.exe"))) {
    $BundledJdk = Join-Path (Split-Path -Parent $Root) ".runtime\download\jdk-17.0.21.1+2"
    if (Test-Path (Join-Path $BundledJdk "bin\java.exe")) {
        $JavaHome = $BundledJdk
    }
}
if ($JavaHome) {
    $env:JAVA_HOME = $JavaHome
    $env:Path = "$JavaHome\bin;$env:Path"
}

if ($MavenBin -and (Test-Path $MavenBin)) {
    $env:Path = "$MavenBin;$env:Path"
} elseif (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    if (Test-Path "D:\IIDEA\apache-maven-3.10.0\bin\mvn.cmd") {
        $env:Path = "D:\IIDEA\apache-maven-3.10.0\bin;$env:Path"
    }
}

$nodeOk = $false
try {
    & node -v *> $null
    if ($LASTEXITCODE -eq 0) { $nodeOk = $true }
} catch {}
if (-not $nodeOk -and (Test-Path "D:\nvm\v24.22.0\node.exe")) {
    $env:Path = "D:\nvm\v24.22.0;$env:Path"
}

New-Item -ItemType Directory -Force -Path $ReleaseDir | Out-Null

Write-Host "=== [1/4] 后端 Spring Boot JAR 打包 ===" -ForegroundColor Cyan
if (-not $SkipBackend) {
    Push-Location (Join-Path $Root "backend")
    try {
        & mvn clean package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "后端 Maven 打包失败" }
        Copy-Item "target\smart-schedule-server-1.0.0.jar" (Join-Path $ReleaseDir "smart-schedule-server-1.0.0.jar") -Force
    } finally {
        Pop-Location
    }
} else {
    Write-Host "跳过后端打包 (-SkipBackend)" -ForegroundColor Yellow
}

Write-Host "=== [2/4] Web 管理后台静态包构建 ===" -ForegroundColor Cyan
Push-Location (Join-Path $Root "admin-web")
try {
    & npm run build
    if ($LASTEXITCODE -ne 0) { throw "管理后台构建失败" }
    $AdminZip = Join-Path $ReleaseDir "admin-web-dist.zip"
    Pack-DirToZip -SourceDir (Join-Path (Get-Location) "dist") -OutFile $AdminZip
} finally {
    Pop-Location
}

Write-Host "=== [3/4] APP H5 演示包构建 (base=$H5Base) ===" -ForegroundColor Cyan
Push-Location (Join-Path $Root "app")
try {
    $env:H5_BASE = $H5Base
    & npm run build:h5
    if ($LASTEXITCODE -ne 0) { throw "APP H5 构建失败" }
    $H5Zip = Join-Path $ReleaseDir "app-h5-dist.zip"
    Pack-DirToZip -SourceDir (Join-Path (Get-Location) "dist\build\h5") -OutFile $H5Zip
} finally {
    Remove-Item Env:H5_BASE -ErrorAction SilentlyContinue
    Pop-Location
}

Write-Host "=== [4/4] Android App uni-app 资源包构建 (.wgt) ===" -ForegroundColor Cyan
Push-Location (Join-Path $Root "app")
try {
    & npm run build:app
    if ($LASTEXITCODE -ne 0) { throw "APP Android 资源编译失败" }
    $WgtOut = Join-Path $ReleaseDir "smart-schedule-app.wgt"
    Pack-DirToZip -SourceDir (Join-Path (Get-Location) "dist\build\app") -OutFile $WgtOut
} finally {
    Pop-Location
}

Write-Host "`n打包完成！产物清单：" -ForegroundColor Green
Get-ChildItem $ReleaseDir | Select-Object Name, Length, LastWriteTime | Format-Table -AutoSize
