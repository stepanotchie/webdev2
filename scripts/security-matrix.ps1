<#
  Week 15 security matrix: runs the 8 required scenarios against the RUNNING app and prints status + result.
  Usage (PowerShell, from the repository root, with the app running and the two accounts provisioned):
      powershell -ExecutionPolicy Bypass -File scripts\security-matrix.ps1
  Passwords are read from my local .env (PROVISION_MANAGER_PASSWORD / PROVISION_READER_PASSWORD). They are never printed.
  Only fictional accounts are used. The script creates ONE temporary owner and deletes it again.
#>
$Base = "http://localhost:8080"
$Work = Join-Path $env:TEMP "clinic-w15"; New-Item -ItemType Directory -Force $Work | Out-Null
$Rows = @()

function Get-EnvValue($name) {
    $line = Get-Content .env | Where-Object { $_ -match "^\s*$name\s*=" } | Select-Object -First 1
    if (-not $line) { throw "$name is missing in .env" }
    return ($line -replace "^\s*$name\s*=\s*", "").Trim()
}

# One HTTP call through curl.exe. $Jar = cookie file (my "browser"). Returns Status + Body.
function Call($Method, $Path, $Jar, $Token = $null, $Json = $null, $Form = $null) {
    $out = Join-Path $Work "body.txt"; Remove-Item $out -ErrorAction SilentlyContinue
    $a = @("-s", "-o", $out, "-w", "%{http_code}", "-X", $Method, "-b", $Jar, "-c", $Jar)
    if ($Token) { $a += @("-H", "X-CSRF-TOKEN: $Token") }
    if ($Json) {
        $f = Join-Path $Work "payload.json"; Set-Content -Path $f -Value $Json -Encoding ascii
        $a += @("-H", "Content-Type: application/json", "--data-binary", "@$f")
    }
    if ($Form) {
        foreach ($k in $Form.Keys) { $a += @("--data-urlencode", "$k=$($Form[$k])") }
    }
    $a += "$Base$Path"
    $status = [int](& curl.exe @a)
    $body = if (Test-Path $out) { Get-Content $out -Raw } else { "" }
    return [pscustomobject]@{ Status = $status; Body = $body }
}

function Get-Csrf($Jar) { return (Call GET "/api/auth/csrf" $Jar).Body | ConvertFrom-Json }

function Login($Jar, $User, $Pass) {
    $c = Get-Csrf $Jar
    $r = Call POST "/api/auth/login" $Jar $c.token $null @{ username = $User; password = $Pass }
    return $r
}

function Owner-Count($Jar) { return ((Call GET "/api/owners?size=1" $Jar).Body | ConvertFrom-Json).totalElements }

function Record($Id, $Who, $What, $Expected, $Actual, $Extra) {
    $ok = if ($Actual -eq $Expected) { "PASS" } else { "FAIL" }
    $script:Rows += [pscustomobject]@{ Case = $Id; Identity = $Who; Request = $What; Expected = $Expected; Actual = $Actual; Result = $ok; Note = $Extra }
}

$mgrPass = Get-EnvValue "PROVISION_MANAGER_PASSWORD"
$rdrPass = Get-EnvValue "PROVISION_READER_PASSWORD"
$anon = Join-Path $Work "anon.jar"; $mgr = Join-Path $Work "mgr.jar"; $rdr = Join-Path $Work "rdr.jar"
Remove-Item $anon, $mgr, $rdr -ErrorAction SilentlyContinue

# S1 anonymous protected read
$r = Call GET "/api/pets" $anon
Record "S1" "anonymous" "GET /api/pets" 401 $r.Status "no session"

# S2 valid login (manager) and S3 invalid password
$r = Login $mgr "clinic.manager" $mgrPass
Record "S2" "clinic.manager" "POST /api/auth/login (valid)" 200 $r.Status $r.Body
$r = Login (Join-Path $Work "bad.jar") "clinic.manager" "definitely-the-wrong-password"
Record "S3" "clinic.manager" "POST /api/auth/login (wrong password)" 401 $r.Status "generic message"

# S4 reader may read
Login $rdr "clinic.reader" $rdrPass | Out-Null
$r = Call GET "/api/pets" $rdr
Record "S4" "clinic.reader" "GET /api/pets" 200 $r.Status "read allowed"

# S5 reader cannot mutate (valid session + VALID csrf token, so the 403 is about the ROLE)
$before = Owner-Count $mgr
$c = Get-Csrf $rdr
$stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$newOwner = "{`"username`":`"w15-test-$stamp`",`"email`":`"w15-test-$stamp@example.com`"}"
$r = Call POST "/api/owners" $rdr $c.token $newOwner
$after = Owner-Count $mgr
Record "S5" "clinic.reader" "POST /api/owners (valid csrf)" 403 $r.Status "owners before=$before after=$after; message: $(($r.Body | ConvertFrom-Json).message)"

# S6 manager may mutate (valid csrf) - then clean up
$c = Get-Csrf $mgr
$r = Call POST "/api/owners" $mgr $c.token $newOwner
$createdId = if ($r.Status -eq 201) { ($r.Body | ConvertFrom-Json).id } else { $null }
Record "S6" "clinic.manager" "POST /api/owners (valid csrf)" 201 $r.Status "new owner id=$createdId"

# S7 missing and invalid CSRF token (valid session + MANAGER role, so the 403 is about CSRF)
$before = Owner-Count $mgr
$r1 = Call POST "/api/owners" $mgr $null "{`"username`":`"w15-nocsrf-$stamp`",`"email`":`"x@example.com`"}"
$r2 = Call POST "/api/owners" $mgr "not-a-real-token" "{`"username`":`"w15-badcsrf-$stamp`",`"email`":`"x@example.com`"}"
$after = Owner-Count $mgr
Record "S7a" "clinic.manager" "POST /api/owners (NO csrf token)" 403 $r1.Status "owners before=$before after=$after; $(($r1.Body | ConvertFrom-Json).message)"
Record "S7b" "clinic.manager" "POST /api/owners (INVALID csrf token)" 403 $r2.Status "owners before=$before after=$after; $(($r2.Body | ConvertFrom-Json).message)"

# cleanup of the temporary owner (manager, valid csrf)
if ($createdId) { $c = Get-Csrf $mgr; Call DELETE "/api/owners/$createdId" $mgr $c.token | Out-Null }

# S8 logout, then REPLAY the old session cookie (copied before logout): the server must have forgotten it
$old = Join-Path $Work "old.jar"; Copy-Item $mgr $old -Force
$c = Get-Csrf $mgr
$r = Call POST "/api/auth/logout" $mgr $c.token
Record "S8a" "clinic.manager" "POST /api/auth/logout" 204 $r.Status "session invalidated on the server"
$r = Call GET "/api/pets" $old
Record "S8b" "clinic.manager (replayed old cookie)" "GET /api/pets after logout" 401 $r.Status "the old session id no longer works"

$Rows | Format-Table Case, Identity, Request, Expected, Actual, Result -AutoSize -Wrap
$Rows | Select-Object Case, Note | Format-Table -AutoSize -Wrap
if (($Rows | Where-Object Result -eq "FAIL").Count -gt 0) { Write-Host "SOME CASES FAILED" -ForegroundColor Red; exit 1 } else { Write-Host "ALL CASES PASSED" -ForegroundColor Green }
