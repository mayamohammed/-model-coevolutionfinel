$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "=== VERSIONS ===" -ForegroundColor Cyan
java -version 2>&1 | Select-Object -First 1
mvn -version 2>&1 | Select-Object -First 1
python --version 2>&1
git --version 2>&1

Write-Host ""
Write-Host "=== JAVA_HOME ===" -ForegroundColor Cyan
if ($env:JAVA_HOME) { Write-Host "[OK] JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Green }
else { Write-Host "[WARN] JAVA_HOME non defini" -ForegroundColor Yellow }

Write-Host ""
Write-Host "=== LIBS PYTHON ===" -ForegroundColor Cyan
$libs = @("flask","scikit-learn","joblib","pandas","numpy","requests","fastapi","uvicorn")
foreach ($lib in $libs) {
    $r = python -c "import $lib; print(getattr($lib,'__version__','ok'))" 2>&1
    if ($r -match "No module|Error") { Write-Host "[MANQUE] $lib   => pip install $lib" -ForegroundColor Red }
    else { Write-Host "[OK] $lib $r" -ForegroundColor Green }
}

Write-Host ""
Write-Host "=== DOSSIERS JAVA ===" -ForegroundColor Cyan
$modules = @("core","analyzer","augmentation","collector","dataset","migrator","predictor","cli","gui")
foreach ($m in $modules) {
    $p = Join-Path $projectRoot $m
    if (Test-Path $p) { Write-Host "[OK] $m" -ForegroundColor Green }
    else { Write-Host "[MANQUE] $m" -ForegroundColor Red }
}

Write-Host ""
Write-Host "=== BUILD JAVA ===" -ForegroundColor Cyan
$ordre = @("core","analyzer","augmentation","collector","dataset","migrator","predictor","cli","gui")
foreach ($m in $ordre) {
    $mp = Join-Path $projectRoot $m
    if (Test-Path $mp) {
        Write-Host "Building $m ..." -ForegroundColor White
        Push-Location $mp
        mvn clean install -DskipTests 2>&1 | Out-Null
        if ($LASTEXITCODE -eq 0) { Write-Host "[OK] $m" -ForegroundColor Green }
        else { Write-Host "[FAIL] $m" -ForegroundColor Red }
        Pop-Location
    }
}

Write-Host ""
Write-Host "=== TERMINE ===" -ForegroundColor Cyan