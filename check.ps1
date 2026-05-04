$projectRoot = "C:\Users\maya mohammed\ecli\model-metamodel-coevolution5"
Write-Host "=== VERSIONS ===" -ForegroundColor Cyan
Write-Host "Java:" -NoNewline; java -version 2>&1 | Select-Object -First 1
Write-Host "Maven:" -NoNewline; mvn -version 2>&1 | Select-Object -First 1
Write-Host "Python:" -NoNewline; python --version 2>&1
Write-Host "Git:" -NoNewline; git --version 2>&1

Write-Host ""
Write-Host "=== JAVA_HOME ===" -ForegroundColor Cyan
if ($env:JAVA_HOME) { Write-Host "[OK] JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Green }
else { Write-Host "[WARN] JAVA_HOME non defini" -ForegroundColor Yellow }

Write-Host ""
Write-Host "=== LIBS PYTHON ===" -ForegroundColor Cyan
$libs = @("flask","scikit-learn","joblib","pandas","numpy","requests","fastapi","uvicorn")
foreach ($lib in $libs) {
    $r = python -c "import $lib; print($lib.__version__)" 2>&1
    if ($r -match "No module|Error") { Write-Host "[MANQUE] $lib" -ForegroundColor Red }
    else { Write-Host "[OK] $lib $r" -ForegroundColor Green }
}

Write-Host ""
Write-Host "=== DOSSIERS PROJET ===" -ForegroundColor Cyan
$paths = @(
    "$projectRoot\core",
    "$projectRoot\migrator",
    "$projectRoot\gui",
    "$projectRoot\analyzer",
    "$projectRoot\predictor",
    "$projectRoot\dataset",
    "$projectRoot\augmentation",
    "$projectRoot\collector",
    "$projectRoot\cli",
    "$projectRoot\core\data\domains\university\models\v1",
    "$projectRoot\core\data\domains\bank\models\v1",
    "$projectRoot\core\data\domains\hospital\models\v1",
    "$projectRoot\data\models-ml",
    "$projectRoot\data\models-ml\best_model.pkl",
    "$projectRoot\python\api"
)
foreach ($p in $paths) {
    if (Test-Path $p) { Write-Host "[OK] $p" -ForegroundColor Green }
    else { Write-Host "[MANQUE] $p" -ForegroundColor Red }
}

Write-Host ""
Write-Host "=== BUILD JAVA ===" -ForegroundColor Cyan
$modules = @("core","analyzer","augmentation","collector","dataset","migrator","predictor","cli","gui")
foreach ($m in $modules) {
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