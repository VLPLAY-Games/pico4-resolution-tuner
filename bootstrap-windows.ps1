$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
if (-not [Environment]::Is64BitOperatingSystem) { throw 'This bundle requires Windows x64.' }
function Get-PortableZip([string]$Url, [string]$Destination) {
    $Archive = Join-Path $PSScriptRoot 'download-pico-temp.zip'
    try {
        Invoke-WebRequest -Uri $Url -OutFile $Archive -UseBasicParsing
        Expand-Archive -LiteralPath $Archive -DestinationPath $Destination -Force
    } finally {
        if (Test-Path -LiteralPath $Archive) { Remove-Item -LiteralPath $Archive }
    }
}
if (-not (Test-Path -LiteralPath 'python\python.exe')) {
    Write-Host 'Downloading portable Python from python.org (first run only)...'
    Get-PortableZip 'https://www.python.org/ftp/python/3.12.10/python-3.12.10-embed-amd64.zip' (Join-Path $PSScriptRoot 'python')
}
if (-not (Test-Path -LiteralPath 'platform-tools\adb.exe')) {
    Write-Host 'Downloading Android Platform Tools from Google (first run only)...'
    Get-PortableZip 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' $PSScriptRoot
}
Write-Host 'Portable dependencies are ready. No system-wide installation was performed.'
