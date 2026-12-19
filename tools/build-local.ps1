param([switch] $Rebuild)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$cache = Join-Path $root '.cache'
$work = Join-Path $root ('.work\' + [Guid]::NewGuid().ToString('N'))
$logs = Join-Path $root 'logs'
$stage = Join-Path $root 'CyberLife.jar.tmp'
$output = Join-Path $root 'CyberLife.jar'
$started = $false
$exitCode = 0

function Run-Git {
    param([string[]] $Arguments)
    & git @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Git failed: $($Arguments -join ' ')" }
}

function Test-Python {
    param([string] $Exe, [string[]] $Prefix, [string] $Code)
    # Windows PowerShell can wrap native stderr in an error record.
    # A missing module is an expected probe result, not a fatal build error.
    $ErrorActionPreference = 'Continue'
    & $Exe @Prefix -c $Code 2>$null | Out-Null
    return ($LASTEXITCODE -eq 0)
}

function Ensure-QuestPython {
    # Reuse an installed Pillow if available. Otherwise use a private venv,
    # never change global Python packages or the feature repositories.
    $venv = Join-Path $cache 'quest-python'
    $venvPython = Join-Path $venv 'Scripts\python.exe'
    if (Test-Path -LiteralPath $venvPython) {
        if (Test-Python -Exe $venvPython -Prefix @() -Code 'from PIL import Image') { $env:PYTHON = $venvPython; return }
    }
    $launchers = @()
    if (Get-Command py -ErrorAction SilentlyContinue) { $launchers += @{exe='py'; prefix=@('-3')} }
    if (Get-Command python -ErrorAction SilentlyContinue) { $launchers += @{exe='python'; prefix=@()} }
    $selected = $null
    foreach ($launcher in $launchers) {
        $prefix = $launcher.prefix
        if (-not (Test-Python -Exe $launcher.exe -Prefix $prefix -Code 'import sys; assert sys.version_info.major == 3')) { continue }
        if ($null -eq $selected) { $selected = $launcher }
        if (Test-Python -Exe $launcher.exe -Prefix $prefix -Code 'from PIL import Image') { return }
    }
    if ($null -eq $selected) {
        throw 'CyberQuest texture generation needs Python 3. Install it with: winget install -e --id Python.Python.3.12 ; reopen PowerShell and rerun.'
    }
    $prefix = $selected.prefix
    & $selected.exe @prefix -m venv $venv
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the local Quest Python environment.' }
    & $venvPython -m pip install Pillow
    if ($LASTEXITCODE -ne 0) { throw 'Could not install Pillow into the local Quest Python environment.' }
    $env:PYTHON = $venvPython
}

try {
    Start-Transcript -Path (Join-Path $root 'build-local.log') -Force | Out-Null
    $started = $true
    foreach ($cmd in @('git','javac','java')) {
        if (-not (Get-Command $cmd -ErrorAction SilentlyContinue)) { throw "$cmd is missing from PATH." }
    }
    $javacVersion = (& javac -version | Out-String).Trim()
    if ($javacVersion -notmatch '^javac 17(\.|$)') { throw 'JDK 17 must be active on PATH.' }
    $lock = Get-Content -LiteralPath (Join-Path $root 'modules.lock.json') -Raw | ConvertFrom-Json
    if ($lock.modules.Count -ne 4) { throw 'Expected four gameplay modules.' }
    New-Item -ItemType Directory -Force -Path $cache,$work,$logs | Out-Null
    $mergeArgs = @($stage, [string]$lock.release)
    foreach ($m in $lock.modules) {
        if ($m.name -notin @('CyberNpc','CyberRaces','CyberClasses','CyberQuest') -or
            $m.commit -notmatch '^[a-f0-9]{40}$' -or $m.id -ne $m.name.ToLowerInvariant()) {
            throw 'Invalid module lock entry.'
        }
        $jar = Join-Path $cache ($m.name + '-' + $m.commit + '.jar')
        $hashFile = "$jar.sha256"
        $reuse = $false
        if (-not $Rebuild -and (Test-Path -LiteralPath $jar) -and (Test-Path -LiteralPath $hashFile)) {
            $reuse = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -eq
                (Get-Content -LiteralPath $hashFile -Raw).Trim()
        }
        if ($reuse) {
            Write-Host "Using cached $($m.name) $($m.version)"
        } else {
            Write-Host "Building $($m.name) $($m.version) at $($m.commit)"
            $gitCache = Join-Path $cache ($m.name + '.git')
            if (-not (Test-Path -LiteralPath $gitCache)) {
                Run-Git -Arguments @('init','--bare',$gitCache)
            }
            # Fetch exactly the locked commit. Existing sibling checkouts are untouched.
            & git -C $gitCache rev-parse --verify --quiet "$($m.commit)^{commit}" | Out-Null
            if ($LASTEXITCODE -ne 0) {
                $url = "https://github.com/Cyberspectraa/$($m.name).git"
                Run-Git -Arguments @('-C',$gitCache,'fetch','--no-tags','--depth=1',$url,$m.commit)
            }
            $archive = Join-Path $work ($m.name + '.zip')
            Run-Git -Arguments @('-C',$gitCache,'archive','--format=zip',"--output=$archive",$m.commit)
            $source = Join-Path $work $m.name
            Expand-Archive -LiteralPath $archive -DestinationPath $source
            if ($m.name -eq 'CyberQuest' -and -not (Test-Path -LiteralPath (Join-Path $source 'tools\prebuilt-quest-textures.zip'))) {
                Ensure-QuestPython
            }
            $script = Join-Path $source 'tools\build-local.ps1'
            $log = Join-Path $source 'build-local.log'
            # Windows PowerShell transcripts can omit native Gradle output.
            # Capture the child process streams directly and keep its transcript separately.
            $rawLog = Join-Path $logs ($m.name + '.log')
            $previousPreference = $ErrorActionPreference
            try {
                $ErrorActionPreference = 'Continue'
                & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $script -GradleVersion $m.gradle -ModName $m.name -JarPattern $m.jarPattern 2>&1 |
                    ForEach-Object { $_.ToString() } |
                    Tee-Object -FilePath $rawLog
                $buildExit = $LASTEXITCODE
            } finally {
                $ErrorActionPreference = $previousPreference
            }
            if (Test-Path -LiteralPath $log) {
                Copy-Item -LiteralPath $log -Destination (Join-Path $logs ($m.name + '.transcript.log')) -Force
            }
            if ($buildExit -ne 0) { throw "$($m.name) build failed. See logs\$($m.name).log." }
            $built = Join-Path $source ($m.name + '.jar')
            if (-not (Test-Path -LiteralPath $built)) { throw "No compiled JAR from $($m.name)." }
            Copy-Item -LiteralPath $built -Destination $jar -Force
            (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash | Set-Content -LiteralPath $hashFile -Encoding ASCII
        }
        $mergeArgs += @([string]$m.id,[string]$m.version,$jar)
    }
    # Java 17 source-file launcher: no additional build dependency.
    & java (Join-Path $PSScriptRoot 'MergeMods.java') @mergeArgs
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $stage)) { throw 'CyberLife packaging failed.' }
    # Replace the previous working output only after all steps succeed.
    if (Test-Path -LiteralPath $output) {
        # Windows PowerShell can pass a null string as an invalid empty path.
        $backup = Join-Path $cache 'CyberLife.previous.jar'
        [System.IO.File]::Replace($stage, $output, $backup)
    } else {
        [System.IO.File]::Move($stage,$output)
    }
    Write-Host "SUCCESS: $output" -ForegroundColor Green
    Write-Host 'Use this JAR INSTEAD OF the four standalone gameplay JARs, on both client and server.'
    # Logs and successful compiled modules are retained; remove disposable build trees.
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
} catch {
    Write-Host "BUILD FAILED: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'Share build-local.log and the relevant logs\*.log.'
    $exitCode = 1
} finally {
    if (Test-Path -LiteralPath $stage) { Remove-Item -LiteralPath $stage -Force -ErrorAction SilentlyContinue }
    if ($started) { Stop-Transcript | Out-Null }
}
exit $exitCode
