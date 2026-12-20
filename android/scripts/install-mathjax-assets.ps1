$ErrorActionPreference = "Stop"

# Run from any working directory. Downloads the official MathJax 3.2.2 npm
# distribution and copies its complete browser component tree into Android assets.
$androidRoot = Split-Path -Parent $PSScriptRoot
$assetsRoot = Join-Path $androidRoot "app/src/main/assets/mathjax"
$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) "hsc-academic-mathjax-3.2.2"

New-Item -ItemType Directory -Force -Path $tempRoot | Out-Null
Push-Location $tempRoot
try {
    $archiveName = (& npm pack mathjax@3.2.2 --pack-destination $tempRoot --silent | Select-Object -Last 1)
    if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($archiveName)) {
        throw "npm pack failed. Check Node.js/npm and internet access, then retry."
    }

    $archivePath = Join-Path $tempRoot $archiveName
    if (-not (Test-Path $archivePath)) {
        throw "MathJax npm archive was not created: $archivePath"
    }

    $extractRoot = Join-Path $tempRoot "unpacked"
    if (Test-Path $extractRoot) { Remove-Item $extractRoot -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $extractRoot | Out-Null
    & tar -xzf $archivePath -C $extractRoot
    if ($LASTEXITCODE -ne 0) { throw "Could not extract the MathJax archive." }

    $sourceRoot = Join-Path $extractRoot "package/es5"
    $entryPoint = Join-Path $sourceRoot "tex-chtml.js"
    if (-not (Test-Path $entryPoint)) {
        throw "The expected MathJax 3 browser component was not found in the npm package."
    }

    if (Test-Path $assetsRoot) { Remove-Item $assetsRoot -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $assetsRoot | Out-Null
    Copy-Item -Path (Join-Path $sourceRoot "*") -Destination $assetsRoot -Recurse -Force

    $installedEntry = Join-Path $assetsRoot "tex-chtml.js"
    $size = (Get-Item $installedEntry).Length
    if ($size -lt 100000) {
        throw "MathJax entry point is unexpectedly small ($size bytes). Assets were not installed correctly."
    }

    Write-Host "MathJax 3.2.2 assets installed: $assetsRoot"
    Write-Host "tex-chtml.js size: $size bytes"
}
finally {
    Pop-Location
}
