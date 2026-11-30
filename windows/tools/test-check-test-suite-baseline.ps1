# Negative-control tests for tools/check-test-suite-baseline.ps1
#
# WHY THIS FILE EXISTS
#   The gate has no negative fixtures: only a real TRX proves it does not
#   false-positive, and nothing proves a given rule actually rejects the
#   tampering it claims to reject. This script derives one tampered copy of a
#   committed, known-good results set per rule and asserts that the gate exits
#   non-zero with that rule's own message.
#
#   The clean fixture (windows/tools/fixtures/test-suite-baseline-clean.zip) is
#   the real two-suite corpus that passes the gate today. It is committed as a
#   zip so the raw 2.7 MB TRX does not enter the history.
#
#   One derived variant ("failed log") turns two passing rows into Error rows,
#   adds their ErrorInfo evidence and a matching ResultSummary/RunInfos block,
#   and adjusts the baseline outcome split. It is green on this gate (a run
#   whose Error bucket is non-zero but whose failed bucket is zero is accepted),
#   and it is the only way to reach the failure-log clock rules: the clean
#   corpus has no failure log at all.
#
# USAGE
#   pwsh -NoProfile -File windows/tools/test-check-test-suite-baseline.ps1
#   Exit 0 = every case behaved; exit 1 = at least one case failed.
#
# ASCII ONLY on purpose, matching the gate it tests.

[CmdletBinding()]
param(
  [switch]$KeepTemp
)

$ErrorActionPreference = "Stop"

$script:gate = Join-Path $PSScriptRoot "check-test-suite-baseline.ps1"
$script:fixture = Join-Path $PSScriptRoot "fixtures/test-suite-baseline-clean.zip"
foreach ($required in @($script:gate, $script:fixture)) {
  if (-not (Test-Path -LiteralPath $required)) { throw "missing required file: $required" }
}

$script:work = Join-Path ([System.IO.Path]::GetTempPath()) ("mh-gate-negative-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $script:work | Out-Null
$script:launcher = Join-Path $script:work "run-gate.ps1"
@'
param([string]$Gate, [string]$Baseline, [string]$Results)
try {
  & $Gate -BaselinePath $Baseline -ResultsDir $Results | Out-Null
} catch {
  [Console]::Error.WriteLine($_.Exception.Message)
  exit 1
}
exit 0
'@ | Set-Content -LiteralPath $script:launcher -Encoding utf8

$script:results = New-Object System.Collections.Generic.List[object]
$script:caseSeq = 0

function Get-Raw([string]$Path) { return [System.IO.File]::ReadAllText($Path) }

function Set-Raw([string]$Path, [string]$Text) {
  [System.IO.File]::WriteAllText($Path, $Text, (New-Object System.Text.UTF8Encoding($false)))
}

# Replace exactly the first occurrence, so a mutation that targets one row does
# not also rewrite the other 1972 rows.
function Replace-First([string]$Text, [string]$Needle, [string]$Replacement, [string]$What) {
  $i = $Text.IndexOf($Needle, [System.StringComparison]::Ordinal)
  if ($i -lt 0) { throw "mutation anchor not found: $What" }
  return $Text.Substring(0, $i) + $Replacement + $Text.Substring($i + $Needle.Length)
}

# A stamp without an explicit offset that still names the same instant: render
# the instant in the local zone, which is the zone an offset-less stamp is
# parsed in. Keeps the row/window checks from firing before the offset rule.
function Remove-Explicit-Offset([string]$Stamp) {
  $dto = [System.DateTimeOffset]::Parse($Stamp, [System.Globalization.CultureInfo]::InvariantCulture)
  return $dto.ToLocalTime().ToString("yyyy-MM-ddTHH:mm:ss.fffffff", [System.Globalization.CultureInfo]::InvariantCulture)
}

function Format-Clock([System.TimeSpan]$Span) {
  return ('{0:00}:{1:00}:{2:00}.{3:00}' -f $Span.Hours, $Span.Minutes, $Span.Seconds, [int][math]::Floor($Span.Milliseconds / 10))
}

function Invoke-Gate([string]$Dir) {
  $baseline = Join-Path $Dir "baseline.json"
  $out = & pwsh -NoProfile -File $script:launcher -Gate $script:gate -Baseline $baseline -Results $Dir 2>&1
  $code = $LASTEXITCODE
  $text = (@($out) | ForEach-Object { [string]$_ }) -join "`n"
  return [pscustomobject]@{ Code = $code; Text = $text }
}

function New-Case([string]$BaseDir) {
  $script:caseSeq++
  $dir = Join-Path $script:work ("case-" + $script:caseSeq.ToString("00"))
  Copy-Item -LiteralPath $BaseDir -Destination $dir -Recurse
  return $dir
}

function Add-Result([string]$Name, [bool]$Ok, [string]$Detail) {
  $script:results.Add([pscustomobject]@{ Name = $Name; Ok = $Ok; Detail = $Detail })
  if ($Ok) {
    Write-Host ("PASS {0}" -f $Name)
  } else {
    Write-Host ("FAIL {0} :: {1}" -f $Name, $Detail)
  }
}

function Assert-Gate([string]$Name, [string]$BaseDir, [scriptblock]$Mutate, [string[]]$Markers, [int]$ExpectedExit) {
  $dir = New-Case $BaseDir
  try {
    & $Mutate $dir
  } catch {
    Add-Result $Name $false ("mutation failed: " + $_.Exception.Message)
    return
  }
  $g = Invoke-Gate $dir
  $missing = @()
  foreach ($m in $Markers) {
    if (-not $g.Text.Contains($m)) { $missing += $m }
  }
  $ok = ($g.Code -eq $ExpectedExit -and $missing.Count -eq 0)
  $detail = "exit=$($g.Code) expected=$ExpectedExit"
  if ($missing.Count -gt 0) { $detail += " missing-marker=" + ($missing -join " | ") }
  Add-Result $Name $ok $detail
  if (-not $ok) {
    $line = ($g.Text -split "`n" | Where-Object { $_ -match 'broken:|mismatched:|ran [0-9]+ tests|does not|carries|declares|writes its attributes|nests|comes after|runs past|goes backwards' } | Select-Object -First 1)
    if ($null -eq $line) { $line = $g.Text }
    Write-Host ("     gate said: " + ([string]$line).Trim())
  }
}

function Get-Trx([string]$Dir) { return Join-Path $Dir "windows-tests.trx" }

# Build the green failure-log variant described at the top of this file.
function New-FailedFixture([string]$CleanDir, [string]$DestDir) {
  Copy-Item -LiteralPath $CleanDir -Destination $DestDir -Recurse
  $trx = Get-Trx $DestDir
  $doc = New-Object System.Xml.XmlDocument
  $doc.PreserveWhitespace = $true
  $doc.Load($trx)
  $ns = $doc.DocumentElement.NamespaceURI

  $times = $doc.SelectSingleNode("/*[local-name()='TestRun']/*[local-name()='Times']")
  $runStart = [System.DateTimeOffset]::Parse([string]$times.start, [System.Globalization.CultureInfo]::InvariantCulture)

  $rows = @($doc.SelectNodes("//*[local-name()='Results']/*[local-name()='UnitTestResult']"))
  $candidates = @($rows | Where-Object { $_.outcome -eq 'Passed' -and $_.testName -notmatch '[()]' } |
    Sort-Object { [System.DateTimeOffset]::Parse($_.endTime, [System.Globalization.CultureInfo]::InvariantCulture) })
  $picked = @()
  foreach ($candidate in $candidates) {
    $clash = $false
    foreach ($other in $picked) {
      if ($candidate.testName.IndexOf($other.testName, [System.StringComparison]::Ordinal) -ge 0 -or
          $other.testName.IndexOf($candidate.testName, [System.StringComparison]::Ordinal) -ge 0) { $clash = $true; break }
    }
    if (-not $clash) { $picked += $candidate }
    if ($picked.Count -eq 2) { break }
  }
  if ($picked.Count -ne 2) { throw "could not pick two non-overlapping passing rows" }

  $items = @()
  foreach ($row in $picked) {
    if ($null -eq $row.SelectSingleNode("*[local-name()='Output']")) {
      $output = $doc.CreateElement('Output', $ns)
      $evidence = $doc.CreateElement('ErrorInfo', $ns)
      $message = $doc.CreateElement('Message', $ns)
      $message.InnerText = 'negative-control failure'
      [void]$evidence.AppendChild($message)
      [void]$output.AppendChild($evidence)
      [void]$row.AppendChild($output)
    }
    $row.SetAttribute('outcome', 'Error')
    $stamp = [System.DateTimeOffset]::Parse([string]$row.endTime, [System.Globalization.CultureInfo]::InvariantCulture)
    $clock = Format-Clock ($stamp - $runStart)
    $line = '[xUnit.net ' + $clock + ']     ' + [string]$row.testName + ' [FAIL]'
    $items += [pscustomobject]@{ Stamp = $stamp; Machine = [string]$row.computerName; Line = $line }
  }

  $summary = $doc.SelectSingleNode("/*[local-name()='TestRun']/*[local-name()='ResultSummary']")
  $counters = $summary.SelectSingleNode("*[local-name()='Counters']")
  $counters.SetAttribute('passed', [string]([int]$counters.passed - 2))
  $counters.SetAttribute('error', [string]([int]$counters.error + 2))
  $summary.SetAttribute('outcome', 'Error')

  $runInfos = $doc.CreateElement('RunInfos', $ns)
  foreach ($item in $items) {
    $ri = $doc.CreateElement('RunInfo', $ns)
    $ri.SetAttribute('computerName', $item.Machine)
    $ri.SetAttribute('outcome', 'Failed')
    $ri.SetAttribute('timestamp', $item.Stamp.ToString("yyyy-MM-ddTHH:mm:ss.fffffffzzz", [System.Globalization.CultureInfo]::InvariantCulture))
    $text = $doc.CreateElement('Text', $ns)
    $text.InnerText = $item.Line
    [void]$ri.AppendChild($text)
    [void]$runInfos.AppendChild($ri)
  }
  [void]$summary.AppendChild($runInfos)
  $doc.Save($trx)

  $baselinePath = Join-Path $DestDir "baseline.json"
  $baseline = Get-Content -LiteralPath $baselinePath -Raw | ConvertFrom-Json
  $entry = @($baseline.suites)[0]
  $entry.outcomes.Passed = [int]$entry.outcomes.Passed - 2
  $entry.outcomes | Add-Member -NotePropertyName Error -NotePropertyValue 2
  $baseline | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $baselinePath -Encoding utf8
}

$crashed = $false
try {
# --- extract the committed clean fixture ------------------------------------
$clean = Join-Path $script:work "clean"
Expand-Archive -LiteralPath $script:fixture -DestinationPath $clean
foreach ($name in @("windows-tests.trx", "webdav-tests.trx", "baseline.json")) {
  if (-not (Test-Path -LiteralPath (Join-Path $clean $name))) { throw "fixture zip is missing $name" }
}

# --- NC0: the committed clean corpus is green ------------------------------
$g = Invoke-Gate $clean
Add-Result "NC0 clean control (exit 0)" ($g.Code -eq 0) ("exit=$($g.Code)")
if ($g.Code -ne 0) {
  Write-Host "     gate said: $($g.Text)"
}

# --- NC0b: the derived failure-log corpus is green -------------------------
$failed = Join-Path $script:work "failed"
try {
  New-FailedFixture $clean $failed
  $g = Invoke-Gate $failed
  Add-Result "NC0b failure-log control (exit 0)" ($g.Code -eq 0) ("exit=$($g.Code)")
  if ($g.Code -ne 0) { Write-Host "     gate said: $($g.Text)" }
} catch {
  Add-Result "NC0b failure-log control (exit 0)" $false ("build failed: " + $_.Exception.Message)
}

$haveFailed = Test-Path -LiteralPath (Join-Path $failed "windows-tests.trx")

# --- rule: runInfo/deployment ownership ------------------------------------
# At this head the ownership layer is shadowed by the later child-vocabulary
# layer: a RunInfo parked under Deployment is refused before the ownership
# block runs, so the stable marker is the child-vocabulary one. The tampering
# is still refused; see the report.
Assert-Gate "runInfo/deployment ownership (RunInfo under Deployment)" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '<Deployment runDeploymentRoot="[^"]*" />')
  if (-not $match.Success) { throw "Deployment anchor not found" }
  $replacement = $match.Value.Replace(' />', '><RunInfo /></Deployment>')
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Deployment")
} @("RunInfo inside Deployment") 1

# --- rule: baseline total ---------------------------------------------------
# Lowering the expected total is a warning by design (the suite may grow). The
# red direction is an expected total above what ran, so raise expected and the
# outcome split together to keep the baseline internally consistent.
Assert-Gate "baseline total above the run (dropped cases)" $clean {
  param($dir)
  $path = Join-Path $dir "baseline.json"
  $baseline = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
  $entry = @($baseline.suites)[0]
  $entry.expected = [int]$entry.expected + 1
  $entry.outcomes.Passed = [int]$entry.outcomes.Passed + 1
  $baseline | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $path -Encoding utf8
} @("cases were dropped or skipped") 1

# --- rule: RunInfo timestamp outside its result row's window ---------------
Assert-Gate "RunInfo timestamp outside its result row window" $(if ($haveFailed) { $failed } else { $clean }) {
  param($dir)
  $trx = Get-Trx $dir
  $doc = New-Object System.Xml.XmlDocument
  $doc.PreserveWhitespace = $true
  $doc.Load($trx)
  $times = $doc.SelectSingleNode("/*[local-name()='TestRun']/*[local-name()='Times']")
  $items = @($doc.SelectNodes("//*[local-name()='RunInfos']/*[local-name()='RunInfo']"))
  if ($items.Count -lt 1) { throw "no RunInfo items" }
  $items[0].SetAttribute('timestamp', [string]$times.finish)
  $doc.Save($trx)
} @("is timestamped outside that row's own run window") 1

# --- rule: RunInfo text clocks out of chronological order ------------------
Assert-Gate "RunInfo text clocks out of chronological order" $(if ($haveFailed) { $failed } else { $clean }) {
  param($dir)
  $trx = Get-Trx $dir
  $doc = New-Object System.Xml.XmlDocument
  $doc.PreserveWhitespace = $true
  $doc.Load($trx)
  $items = @($doc.SelectNodes("//*[local-name()='RunInfos']/*[local-name()='RunInfo']"))
  if ($items.Count -lt 2) { throw "need two RunInfo items" }
  $parent = $items[0].ParentNode
  [void]$parent.RemoveChild($items[0])
  [void]$parent.InsertAfter($items[0], $items[1])
  $doc.Save($trx)
} @("goes backwards") 1

# --- rule: phase ledger out of order ---------------------------------------
Assert-Gate "phase ledger out of order" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $startMatch = [regex]::Match($raw, '(?m)^\[xUnit\.net [0-9:.]+\][ \t]+Starting:[ \t]+MediaHub\.Tests&#xD;\r?$')
  if (-not $startMatch.Success) { throw "Starting phase line not found" }
  $lineStart = $startMatch.Index
  $lineEnd = $startMatch.Index + $startMatch.Length
  if ($lineEnd -lt $raw.Length -and $raw[$lineEnd] -eq "`n") { $lineEnd++ }
  $line = $raw.Substring($lineStart, $lineEnd - $lineStart)
  $without = $raw.Remove($lineStart, $lineEnd - $lineStart)
  $discMatch = [regex]::Match($without, '(?m)^\[xUnit\.net [0-9:.]+\][ \t]+Discovering:[ \t]+MediaHub\.Tests')
  if (-not $discMatch.Success) { throw "Discovering phase line not found" }
  Set-Raw $trx $without.Insert($discMatch.Index, $line)
} @("the four phase lines are not in the order") 1

# --- rule: phase clock finishing beyond the run window ---------------------
Assert-Gate "phase clock finished beyond the run window" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '\[xUnit\.net 00:00:07\.88\][ \t]+Finished:[ \t]+MediaHub\.Tests')
  if (-not $match.Success) { throw "Finished phase line not found" }
  $replacement = $match.Value.Replace('00:00:07.88', '00:00:09.00')
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Finished phase line")
} @("runs past the run window") 1

# --- rule: RunInfo clock/timestamp offset disagrees with Times.start -------
Assert-Gate "RunInfo offset inconsistent with Times.start" $(if ($haveFailed) { $failed } else { $clean }) {
  param($dir)
  $trx = Get-Trx $dir
  $doc = New-Object System.Xml.XmlDocument
  $doc.PreserveWhitespace = $true
  $doc.Load($trx)
  $items = @($doc.SelectNodes("//*[local-name()='RunInfos']/*[local-name()='RunInfo']"))
  if ($items.Count -lt 1) { throw "no RunInfo items" }
  $text = $items[0].SelectSingleNode("*[local-name()='Text']")
  $value = [string]$text.InnerText
  $prefix = '[xUnit.net '
  $i = $value.IndexOf($prefix)
  if ($i -lt 0) { throw "xUnit envelope not found" }
  $clockStart = $i + $prefix.Length
  $clockEnd = $value.IndexOf(']', $clockStart)
  $clock = [System.TimeSpan]::ParseExact($value.Substring($clockStart, $clockEnd - $clockStart), 'hh\:mm\:ss\.ff', [System.Globalization.CultureInfo]::InvariantCulture)
  $newClock = Format-Clock $clock.Subtract([System.TimeSpan]::FromMilliseconds(250))
  $text.InnerText = $value.Substring(0, $clockStart) + $newClock + $value.Substring($clockEnd)
  $doc.Save($trx)
} @("is not one run") 1

# --- rule: Starting phase clock after the first result row -----------------
Assert-Gate "Starting phase clock after the first result row" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '\[xUnit\.net 00:00:00\.46\][ \t]+Starting:[ \t]+MediaHub\.Tests')
  if (-not $match.Success) { throw "Starting phase line not found" }
  $replacement = $match.Value.Replace('00:00:00.46', '00:00:01.50')
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Starting phase line")
} @("comes after the first result row") 1

# --- rule: Times start/finish without an explicit UTC offset ---------------
Assert-Gate "Times start without an explicit UTC offset" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '(<Times [^>]*start=")([^"]+)(")')
  if (-not $match.Success) { throw "Times.start not found" }
  $replacement = $match.Groups[1].Value + (Remove-Explicit-Offset $match.Groups[2].Value) + $match.Groups[3].Value
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Times.start")
} @("Times.start", "carries no explicit UTC offset") 1

# --- rule: UnitTestResult startTime/endTime without an explicit offset -----
Assert-Gate "UnitTestResult endTime without an explicit UTC offset" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '(endTime=")([^"]+)(")')
  if (-not $match.Success) { throw "UnitTestResult endTime not found" }
  $replacement = $match.Groups[1].Value + (Remove-Explicit-Offset $match.Groups[2].Value) + $match.Groups[3].Value
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "UnitTestResult endTime")
} @("result row instant(s) carry no explicit UTC offset") 1

# --- rule: RunInfo timestamp without an explicit offset --------------------
Assert-Gate "RunInfo timestamp without an explicit UTC offset" $(if ($haveFailed) { $failed } else { $clean }) {
  param($dir)
  $trx = Get-Trx $dir
  $doc = New-Object System.Xml.XmlDocument
  $doc.PreserveWhitespace = $true
  $doc.Load($trx)
  $items = @($doc.SelectNodes("//*[local-name()='RunInfos']/*[local-name()='RunInfo']"))
  if ($items.Count -lt 1) { throw "no RunInfo items" }
  $items[0].SetAttribute('timestamp', (Remove-Explicit-Offset ([string]$items[0].timestamp)))
  $doc.Save($trx)
} @("a RunInfo timestamp", "carries no explicit UTC offset") 1

# --- rule: TestRun direct children not in the canonical order --------------
Assert-Gate "TestRun sections out of the canonical order" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $start = $raw.IndexOf('<TestSettings ', [System.StringComparison]::Ordinal)
  $endTag = '</TestSettings>'
  $end = $raw.IndexOf($endTag, [System.StringComparison]::Ordinal)
  if ($start -lt 0 -or $end -lt 0) { throw "TestSettings block not found" }
  $end += $endTag.Length
  $block = $raw.Substring($start, $end - $start)
  $rest = $raw.Remove($start, $end - $start)
  $rest = Replace-First $rest '</TestRun>' ($block + "`n</TestRun>") "TestRun close"
  Set-Raw $trx $rest
} @("declares its direct children as") 1

# --- rule: duration not in the writer's 7-digit fractional shape -----------
Assert-Gate "row duration not in hh:mm:ss.fffffff shape" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, 'duration="([0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{7})"')
  if (-not $match.Success) { throw "duration not found" }
  $shorter = $match.Groups[1].Value.Substring(0, $match.Groups[1].Value.Length - 1)
  $replacement = 'duration="' + $shorter + '"'
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "duration")
} @("not written as hh:mm:ss.fffffff") 1

# --- rule: unknown attribute on an element ---------------------------------
Assert-Gate "unknown attribute on Times" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  if ($raw.IndexOf('<Times ', [System.StringComparison]::Ordinal) -lt 0) { throw "Times tag not found" }
  Set-Raw $trx (Replace-First $raw '<Times ' '<Times bogus="1" ' "Times tag")
} @("carries an attribute the writer does not emit") 1

# --- rule: more than one time zone across the file -------------------------
Assert-Gate "two UTC offsets in one results file" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, 'creation="([^"]*)\+08:00"')
  if (-not $match.Success) { throw "Times.creation +08:00 not found" }
  $replacement = 'creation="' + $match.Groups[1].Value + '+09:00"'
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Times.creation")
} @("different UTC offsets") 1

# --- rule: disallowed child element under a parent -------------------------
Assert-Gate "disallowed child under Counters" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '<Counters [^>]*/>')
  if (-not $match.Success) { throw "Counters tag not found" }
  $replacement = $match.Value.Substring(0, $match.Value.Length - 2) + '><Bogus /></Counters>'
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Counters tag")
} @("nests a child the writer does not place there", "Bogus inside Counters") 1

# --- rule: direct text on an element that must not carry it ----------------
Assert-Gate "direct text under Counters" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '<Counters [^>]*/>')
  if (-not $match.Success) { throw "Counters tag not found" }
  $replacement = $match.Value.Substring(0, $match.Value.Length - 2) + '>note</Counters>'
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "Counters tag")
} @("carries text the writer does not put there", "text inside Counters") 1

# --- rule: attributes not in the writer's canonical order ------------------
Assert-Gate "attributes out of the writer's order" $clean {
  param($dir)
  $trx = Get-Trx $dir
  $raw = Get-Raw $trx
  $match = [regex]::Match($raw, '<TestRun id="([^"]*)" name="([^"]*)"')
  if (-not $match.Success) { throw "TestRun id/name not found" }
  $replacement = '<TestRun name="' + $match.Groups[2].Value + '" id="' + $match.Groups[1].Value + '"'
  Set-Raw $trx (Replace-First $raw $match.Value $replacement "TestRun attributes")
} @("writes its attributes in an order the writer never uses") 1

# --- summary ---------------------------------------------------------------
$totalCases = 0
$passed = 0
$failedCount = 0
foreach ($r in $script:results) {
  $totalCases++
  if ($r.Ok) { $passed++ } else { $failedCount++ }
}
Write-Host ""
Write-Host ("cases=" + $totalCases + " passed=" + $passed + " failed=" + $failedCount)
if ($failedCount -gt 0) {
  Write-Host "FAILED CASES:"
  foreach ($r in $script:results) {
    if (-not $r.Ok) { Write-Host ("  - " + $r.Name + " :: " + $r.Detail) }
  }
} else {
  Write-Host "ALL CASES PASSED"
}

} catch {
  $crashed = $true
  Write-Host ("ERROR " + $_.Exception.Message)
} finally {
  if (-not $KeepTemp) {
    Remove-Item -LiteralPath $script:work -Recurse -Force -ErrorAction SilentlyContinue
  } else {
    Write-Host ("temp kept at " + $script:work)
  }
}

if ($crashed -or $failedCount -gt 0) { exit 1 }
exit 0
