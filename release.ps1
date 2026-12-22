# Makes the in-house release: the files the game needs, taken from one commit, in a folder of
# their own that the Starsector mods folder links to. Work in progress in the repo is never loaded.
#   powershell -ExecutionPolicy Bypass -File release.ps1 -Commit 713de6d
param(
  [string]$Commit = "HEAD",
  [string]$Target = "D:\Starsector modding\nomadic-fleet-fork-release"
)

$root = $PSScriptRoot
$paths = @("mod_info.json", "nomadic_fleet.version", "data", "graphics", "jars/NomadicFleet.jar",
  "LICENSE", "README.md", "changelog.txt")

function Stop-Release([string]$msg) {
  Write-Host "RELEASE FAILED: $msg" -ForegroundColor Red
  exit 1
}

# A running game holds the release's jar open.
$game = Get-Process java, javaw -ErrorAction SilentlyContinue |
  Where-Object { $_.MainWindowTitle -like "Starsector*" }
if ($game) { Stop-Release "Starsector is running; close it first" }

$id = (& git -C $root rev-parse --short $Commit) 2>$null
if ($LASTEXITCODE -ne 0 -or -not $id) { Stop-Release "no commit '$Commit'" }

$tar = Join-Path $env:TEMP "nomad-release-$id.tar"
& git -C $root archive --format=tar -o $tar $id @paths
if ($LASTEXITCODE -ne 0) { Stop-Release "git archive exited with $LASTEXITCODE" }

if (Test-Path $Target) {
  # Only ever empty a folder this script made: it has RELEASE.txt and no .git.
  if ((Test-Path (Join-Path $Target ".git")) -or
      ((Get-ChildItem -Force $Target | Measure-Object).Count -gt 0 -and
       -not (Test-Path (Join-Path $Target "RELEASE.txt")))) {
    Stop-Release "$Target is not a release folder made by this script; not touching it"
  }
  Get-ChildItem -Force $Target | Remove-Item -Recurse -Force
} else {
  New-Item -ItemType Directory -Force $Target | Out-Null
}
& (Join-Path $env:SystemRoot "System32\tar.exe") -xf $tar -C $Target
$extracted = $LASTEXITCODE
Remove-Item -Force $tar
if ($extracted -ne 0) { Stop-Release "tar exited with $extracted" }

$when = Get-Date -Format "yyyy-MM-dd HH:mm"
$subject = (& git -C $root log -1 --format=%s $id)
Set-Content -Encoding utf8 (Join-Path $Target "RELEASE.txt") "In-house release of commit $id ($subject), made $when."
Write-Host "Released $id to $Target" -ForegroundColor Green
