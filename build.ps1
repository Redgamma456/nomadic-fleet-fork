# Builds jars/NomadicFleet.jar from src/ with the JDK that ships inside Starsector.
#   powershell -ExecutionPolicy Bypass -File build.ps1
#   powershell -ExecutionPolicy Bypass -File build.ps1 -Starsector "D:\Games\Starsector"
param(
  [string]$Starsector = "C:\Program Files (x86)\Fractal Softworks\Starsector"
)

$root = $PSScriptRoot
$bin = Join-Path $Starsector "jre\bin"
$mods = Join-Path $Starsector "mods"
$build = Join-Path $root "build"
$classes = Join-Path $build "classes"
$lib = Join-Path $build "lib"

function Stop-Build([string]$msg) {
  Write-Host "BUILD FAILED: $msg" -ForegroundColor Red
  exit 1
}

# The jar of an installed mod, found by the id in its mod_info.json.
function Find-ModJar([string]$modId, [string]$jarName) {
  foreach ($dir in Get-ChildItem $mods -Directory) {
    $info = Join-Path $dir.FullName "mod_info.json"
    $jar = Join-Path $dir.FullName "jars\$jarName"
    if ((Test-Path $info) -and (Test-Path $jar) -and
        ((Get-Content $info -Raw) -match "`"id`"\s*:\s*`"$modId`"")) {
      return $jar
    }
  }
  Stop-Build "no installed mod with id '$modId' and jars\$jarName in $mods"
}

if (-not (Test-Path (Join-Path $bin "javac.exe"))) { Stop-Build "no javac.exe in $bin" }

# Compile-only dependencies that need not be installed: their jars are fetched once into build\lib.
#   Captain's Quarters: nomad.crossmod.NomadFurnishingEffect
#   Console Commands:   nomad.console.*
$downloads = @(
  @{ Name = "CaptainsQuarters"; Url = "https://github.com/mamick2006/captains-quarters/releases/download/2.0.2/CaptainsQuarters.zip" },
  @{ Name = "ConsoleCommands"; Url = "https://github.com/LazyWizard/console-commands/releases/download/4.0.9/ConsoleCommands.zip" }
)
$libJars = @()
foreach ($d in $downloads) {
  $dir = Join-Path $lib $d.Name
  if (-not (Test-Path $dir)) {
    Write-Host "Downloading $($d.Name) (compile-only dependency)..."
    $tmp = Join-Path $lib "$($d.Name)-tmp"
    New-Item -ItemType Directory -Force $tmp | Out-Null
    $zip = Join-Path $tmp "download.zip"
    Invoke-WebRequest $d.Url -OutFile $zip -UseBasicParsing
    Expand-Archive $zip -DestinationPath (Join-Path $tmp "x") -Force
    New-Item -ItemType Directory -Force $dir | Out-Null
    Get-ChildItem (Join-Path $tmp "x") -Recurse -Filter *.jar | Copy-Item -Destination $dir
    Remove-Item $tmp -Recurse -Force
  }
  $libJars += Get-ChildItem $dir -Filter *.jar | ForEach-Object { $_.FullName }
}

# Nexerelin must be installed to build (nomad.crossmod.nex), not to play.
$coreJars = Get-ChildItem (Join-Path $Starsector "starsector-core") -Filter *.jar | ForEach-Object { $_.FullName }
$classpath = ($coreJars + @(
  (Find-ModJar "lunalib" "LunaLib.jar"),
  (Find-ModJar "lw_lazylib" "LazyLib.jar"),
  (Find-ModJar "nexerelin" "ExerelinCore.jar"),
  (Find-ModJar "aotd_vok" "Vok.jar"),
  (Find-ModJar "aotd_theory_of_toolbox" "AoTDToolboxTheory.jar")
) + $libJars) -join ";"

if (Test-Path $classes) { Remove-Item $classes -Recurse -Force }
New-Item -ItemType Directory -Force $classes | Out-Null

# javac reads its arguments from a file: forward slashes, quoted, no BOM.
$q = { param($p) '"' + ($p -replace '\\', '/') + '"' }
$argLines = @("-cp", (& $q $classpath), "-d", (& $q $classes))
$argLines += Get-ChildItem (Join-Path $root "src") -Recurse -Filter *.java | ForEach-Object { & $q $_.FullName }
$argFile = Join-Path $build "javac-args.txt"
[IO.File]::WriteAllLines($argFile, [string[]]$argLines)

Write-Host "Compiling $($argLines.Count - 4) source files..."
& (Join-Path $bin "javac.exe") --release 17 -proc:none -encoding UTF-8 -nowarn "@$argFile"
if ($LASTEXITCODE -ne 0) { Stop-Build "javac exited with $LASTEXITCODE" }

$jarOut = Join-Path $root "jars\NomadicFleet.jar"
& (Join-Path $bin "jar.exe") --create --file $jarOut -C $classes .
if ($LASTEXITCODE -ne 0) { Stop-Build "jar exited with $LASTEXITCODE" }

Write-Host "Built $jarOut" -ForegroundColor Green
