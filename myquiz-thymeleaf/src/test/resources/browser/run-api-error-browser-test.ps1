[CmdletBinding()]
param(
    [string]$BrowserPath
)

$ErrorActionPreference = 'Stop'
$testPage = Join-Path $PSScriptRoot 'api-error.browser-test.html'

if (-not (Test-Path -LiteralPath $testPage)) {
    throw "Browser test page not found: $testPage"
}

function Resolve-BrowserPath {
    param([string]$RequestedPath)

    if ($RequestedPath) {
        if (Test-Path -LiteralPath $RequestedPath -PathType Leaf) {
            return (Resolve-Path -LiteralPath $RequestedPath).Path
        }
        throw "Configured browser was not found: $RequestedPath"
    }

    $candidates = @(
        $env:MYQUIZ_BROWSER_BIN,
        (Join-Path ${env:ProgramFiles} 'Google\Chrome\Application\chrome.exe'),
        (Join-Path ${env:ProgramFiles(x86)} 'Google\Chrome\Application\chrome.exe'),
        (Join-Path ${env:LOCALAPPDATA} 'Google\Chrome\Application\chrome.exe'),
        (Join-Path ${env:ProgramFiles} 'Microsoft\Edge\Application\msedge.exe'),
        (Join-Path ${env:ProgramFiles(x86)} 'Microsoft\Edge\Application\msedge.exe'),
        (Join-Path ${env:LOCALAPPDATA} 'Microsoft\Edge\Application\msedge.exe')
    )

    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate -PathType Leaf)) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    return $null
}

$browser = Resolve-BrowserPath -RequestedPath $BrowserPath
if (-not $browser) {
    Write-Error 'No Chrome/Edge executable found. Set MYQUIZ_BROWSER_BIN or pass -BrowserPath.'
    exit 2
}

$testUri = ([Uri](Resolve-Path -LiteralPath $testPage).Path).AbsoluteUri
$arguments = @(
    '--headless=new',
    '--disable-gpu',
    '--no-sandbox',
    '--allow-file-access-from-files',
    '--virtual-time-budget=1500',
    '--dump-dom',
    $testUri
)

$dom = (& $browser @arguments 2>&1 | Out-String)
if ($LASTEXITCODE -ne 0) {
    Write-Error "Browser exited with code $LASTEXITCODE`n$dom"
    exit $LASTEXITCODE
}

if ($dom -notmatch 'data-test-status="passed"' -or $dom -notmatch 'PASS: api-error browser contract') {
    Write-Error "Browser contract failed or did not finish.`n$dom"
    exit 1
}

Write-Output 'api-error.browser-test.html: passed'
