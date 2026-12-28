<#
    Shared step executor for the BBetter ADB testing system.
    Dot-sourced by bb-adb.ps1 (record, live) and replay.ps1 (replay).

    A "step" is one flat line of the recording grammar:
        START <component> [am-args]       am start -n <pkg>/<component> [extras]
        GRANT <permission>                 pm grant <pkg> <permission>
        CLEAR                              pm clear <pkg>
        APPOP <op> <mode>                  appops set <pkg> <op> <mode>  (GET_USAGE_STATS default|allow)
        TAP id=<idSuffix>                  find-node -Id ... -Tap
        TAP text=<substring>               find-node -Text ... -Tap
        TYPE <text>                        input text (spaces -> %s)
        KEY <code>                         input keyevent <code>
        SWIPE <x1> <y1> <x2> <y2> <durMs>  input swipe
        WAIT <ms>                          Start-Sleep
        ASSERT id=<idSuffix> expect~=<sub> find-node -Id ...; text must contain <sub>
                                           (<sub> empty => node must merely exist)
        ABSENT id=<idSuffix> | text=<sub>  the node must NOT be on screen (find-node exit 1)
        SHOT <label>                       capture-screen -Label <label> (visual
                                           checkpoint PNG; use only for charts /
                                           layout / failure artifacts)

    Invoke-BBStep returns a hashtable: @{ ok = <bool>; info = <string> }.
#>

function Invoke-BBStep {
    param(
        [Parameter(Mandatory)] [string]$Step,
        [string]$Serial   = '',
        [string]$Pkg      = 'io.github.thaguille.bbettercalendar',
        [string]$ScriptDir = $PSScriptRoot
    )

    if (-not $Serial) {
        . (Join-Path $ScriptDir '_device.ps1')
        $Serial = Get-BBSerial -Requested $Serial
    }

    $finder = Join-Path $ScriptDir 'find-node.ps1'
    $shooter = Join-Path $ScriptDir 'capture-screen.ps1'
    $verb   = ($Step -split '\s+', 2)[0]
    $rest   = if ($Step.Length -gt $verb.Length) { $Step.Substring($verb.Length).Trim() } else { '' }

    switch ($verb) {
        'START' {
            # applicationId (-n prefix) != namespace (class names): expand ".foo.Bar" against the namespace.
            # Anything after the component goes to am start as-is (extras: START .configuration.SplashActivity --es k v).
            $tokens = $rest -split '\s+'
            $comp = $tokens[0]
            $extra = @($tokens | Select-Object -Skip 1)
            # A fresh install opens the welcome; walks skip it unless the step sets bb_skip_welcome itself.
            if ($extra -notcontains 'bb_skip_welcome') { $extra += @('--ez', 'bb_skip_welcome', 'true') }
            $cls = if ($comp.StartsWith('.')) { "com.example.bbettercalendar$comp" } else { $comp }
            & adb -s $Serial shell am force-stop $Pkg | Out-Null   # a walk must not depend on who killed the app before
            & adb -s $Serial shell am start -n "$Pkg/$cls" @extra | Out-Null
            return @{ ok = $true; info = "started $rest" }
        }
        'GRANT' {
            & adb -s $Serial shell pm grant $Pkg $rest | Out-Null
            return @{ ok = $true; info = "granted $rest" }
        }
        'APPOP' {
            # pm clear keeps the special accesses; a walk that needs one granted or not sets it here (GET_USAGE_STATS default)
            $p = $rest -split '\s+'
            & adb -s $Serial shell appops set $Pkg @p | Out-Null
            return @{ ok = $true; info = "appop $rest" }
        }
        'CLEAR' {
            & adb -s $Serial shell pm clear $Pkg | Out-Null
            return @{ ok = $true; info = "cleared $Pkg" }
        }
        'TYPE' {
            $escaped = $rest -replace ' ', '%s'
            & adb -s $Serial shell input text $escaped | Out-Null
            return @{ ok = $true; info = "typed '$rest'" }
        }
        'KEY' {
            & adb -s $Serial shell input keyevent $rest | Out-Null
            return @{ ok = $true; info = "key $rest" }
        }
        'SWIPE' {
            $p = $rest -split '\s+'
            & adb -s $Serial shell input swipe $p[0] $p[1] $p[2] $p[3] $p[4] | Out-Null
            return @{ ok = $true; info = "swipe $rest" }
        }
        'WAIT' {
            Start-Sleep -Milliseconds ([int]$rest)
            return @{ ok = $true; info = "waited $rest ms" }
        }
        'TAP' {
            if ($rest -match '^id=(.+)$') {
                # Retry only while the node is missing (right after launch the dump can be of the splash/old window).
                for ($n = 0; $n -lt 4; $n++) {
                    $out = & $finder -Id $Matches[1] -Tap -Serial $Serial
                    if ($LASTEXITCODE -eq 0) { break }
                    Start-Sleep -Milliseconds 1500
                }
                return @{ ok = ($LASTEXITCODE -eq 0); info = ($out -join '; ') }
            } elseif ($rest -match '^text=(.+)$') {
                for ($n = 0; $n -lt 4; $n++) {
                    $out = & $finder -Text $Matches[1] -Tap -Serial $Serial
                    if ($LASTEXITCODE -eq 0) { break }
                    Start-Sleep -Milliseconds 1500
                }
                return @{ ok = ($LASTEXITCODE -eq 0); info = ($out -join '; ') }
            }
            return @{ ok = $false; info = "bad TAP target: $rest" }
        }
        'ASSERT' {
            if ($rest -match '^id=(\S+)(\s+expect~=(.*))?$') {
                $idSuffix = $Matches[1]
                $expect   = if ($Matches[3]) { $Matches[3].Trim() } else { '' }
                for ($n = 0; $n -lt 4; $n++) {
                    $out = & $finder -Id $idSuffix -Serial $Serial
                    if ($LASTEXITCODE -eq 0) { break }
                    Start-Sleep -Milliseconds 1500
                }
                if ($LASTEXITCODE -ne 0) {
                    return @{ ok = $false; info = "ASSERT failed: id=$idSuffix not found" }
                }
                if ($expect) {
                    $actual = if (($out -join "`n") -match "(?s)text='(.*?)' desc=") { $Matches[1] } else { '' }
                    # "7 de 12|7 of 12": any alternative matches (same as bbadb.py).
                    $hit = $false
                    foreach ($alt in ($expect.ToLower() -split '\|')) { if ($alt -and $actual.ToLower().Contains($alt)) { $hit = $true } }
                    if ($hit) {
                        return @{ ok = $true; info = "ASSERT ok: id=$idSuffix text~='$expect' (actual '$actual')" }
                    }
                    return @{ ok = $false; info = "ASSERT failed: id=$idSuffix expected~='$expect' but text='$actual'" }
                }
                return @{ ok = $true; info = "ASSERT ok: id=$idSuffix exists" }
            }
            return @{ ok = $false; info = "bad ASSERT: $rest" }
        }
        'ABSENT' {
            if ($rest -match '^id=(.+)$') { $sel = @('-Id', $Matches[1]) }
            elseif ($rest -match '^text=(.+)$') { $sel = @('-Text', $Matches[1]) }
            else { return @{ ok = $false; info = "bad ABSENT target: $rest" } }
            for ($n = 0; $n -lt 4; $n++) {
                $out = & $finder @sel -Serial $Serial
                if ($LASTEXITCODE -eq 1) { break }
                Start-Sleep -Milliseconds 1500
            }
            if ($LASTEXITCODE -eq 1) { return @{ ok = $true; info = "ABSENT ok: $rest" } }
            return @{ ok = $false; info = "ABSENT failed, still on screen: $($out -join '; ')" }
        }
        'SHOT' {
            $label = if ($rest) { $rest } else { $null }
            $out = & $shooter -Label $label -Serial $Serial
            return @{ ok = ($LASTEXITCODE -eq 0); info = ($out -join '; ') }
        }
        default {
            return @{ ok = $false; info = "unknown step verb: $verb" }
        }
    }
}
