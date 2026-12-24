param(
    [string]$Notes = "Обновление приложения DNS | Зарплата"
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $root

$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.13.1"
if (-not (Test-Path $env:JAVA_HOME)) {
    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
}
$env:GRADLE_OPTS = ""
$env:JAVA_OPTS = ""

$gradleFile = Join-Path $root "app\build.gradle.kts"
$content = Get-Content $gradleFile -Raw
$match = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
if (-not $match.Success) { throw "Не найден versionCode в app/build.gradle.kts" }
$currentCode = [int]$match.Groups[1].Value
$newCode = $currentCode + 1
$newName = "1.$($newCode - 1)"
$tag = "v$newCode"

$content = $content -replace 'versionCode\s*=\s*\d+', "versionCode = $newCode"
$content = $content -replace 'versionName\s*=\s*"[^"]+"', "versionName = `"$newName`""
Set-Content $gradleFile $content -Encoding UTF8

Write-Host "Тесты…"
& "$root\gradlew.bat" ":app:testDebugUnitTest" "--no-daemon"
if ($LASTEXITCODE -ne 0) { throw "Тесты не прошли" }

Write-Host "Сборка release $tag…"
& "$root\gradlew.bat" ":app:assembleRelease" "--no-daemon"
if ($LASTEXITCODE -ne 0) { throw "Сборка не удалась" }

$apk = Join-Path $root "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { throw "APK не найден: $apk" }

$ghCmd = "gh"
$localGh = Join-Path $root ".tools\gh\extracted\bin\gh.exe"
if (-not (Get-Command gh -ErrorAction SilentlyContinue) -and (Test-Path $localGh)) { $ghCmd = $localGh }

$owner = (& $ghCmd api user --jq .login).Trim()
$repo = "DnsSalaryTracker"

git add -A
git commit -m "Release $tag"
git push origin main

& $ghCmd release create $tag $apk --repo "$owner/$repo" --title "DNS Зарплата $newName" --notes $Notes
if ($LASTEXITCODE -ne 0) { throw "Не удалось создать GitHub Release" }

Write-Host "Опубликован релиз $tag. Телефоны получат его при следующей проверке."
