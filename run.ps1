param(
    [string]$Resume = "data/samples/resume.txt",
    [string]$JobDescription = "data/samples/job-description.txt",
    [ValidateSet("English", "Turkish")][string]$Language = "English",
    [ValidateSet("English", "Turkish")][string]$JobLanguage = "English",
    [switch]$CommandLine,
    [switch]$UseDebugger,
    [switch]$Test,
    [switch]$Evaluate,
    [switch]$Cost
)

$ErrorActionPreference = "Stop"
$ProjectRoot = $PSScriptRoot
$BackendRoot = Join-Path $ProjectRoot "backend"
$SourceRoot = Join-Path (Join-Path (Join-Path $BackendRoot "src") "main") "java"
$TestSourceRoot = Join-Path (Join-Path (Join-Path $BackendRoot "src") "test") "java"
$OutputDirectory = Join-Path $BackendRoot "out"
$LibraryDirectory = Join-Path $ProjectRoot "libs"
$PdfBoxJar = Join-Path $LibraryDirectory "pdfbox-app-3.0.8.jar"
$PdfBoxUrl = "https://repo.maven.apache.org/maven2/org/apache/pdfbox/pdfbox-app/3.0.8/pdfbox-app-3.0.8.jar"
$ExpectedSha512 = "768847238f683568507bf73570a2b6fedcbe58b25c7b4f97fba536ba110b290fe96ba065aed58629d41fb94857d76bc1978c2f31d294b553c69f287f71ee9600"

if (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    Write-Error "javac was not found. Install a JDK (Java 21 recommended) and add its bin directory to PATH."
    exit 1
}
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Error "java was not found. Install JDK 21 or newer and add its bin directory to PATH."
    exit 1
}
$JavacVersionOutput = (& javac -version 2>&1 | Out-String)
if ($JavacVersionOutput -notmatch 'javac\s+(\d+)' -or [int]$Matches[1] -lt 21) {
    Write-Error "JDK 21 or newer is required. Found: $JavacVersionOutput"
    exit 1
}
$JavaVersionOutput = (& java --version | Out-String)
if ($JavaVersionOutput -notmatch '(?:java|openjdk)\s+(\d+)' -or [int]$Matches[1] -lt 21) {
    Write-Error "Java 21 or newer is required at runtime. Found: $JavaVersionOutput"
    exit 1
}
if ($UseDebugger -and -not (Get-Command jdb -ErrorAction SilentlyContinue)) {
    Write-Error "jdb was not found. Install a full JDK and add its bin directory to PATH."
    exit 1
}

New-Item -ItemType Directory -Path $LibraryDirectory -Force | Out-Null
if (-not (Test-Path $PdfBoxJar)) {
    Write-Host "Downloading Apache PDFBox standalone library (one-time setup)..."
    Invoke-WebRequest -Uri $PdfBoxUrl -OutFile $PdfBoxJar
}
$ActualSha512 = (Get-FileHash -Path $PdfBoxJar -Algorithm SHA512).Hash.ToLowerInvariant()
if ($ActualSha512 -ne $ExpectedSha512) {
    Remove-Item -Force $PdfBoxJar
    Write-Error "PDFBox checksum mismatch; the downloaded library was removed. Run the launcher again to retry."
    exit 1
}

$JavaFiles = @(Get-ChildItem -Path $SourceRoot -Recurse -File -Filter "*.java" | ForEach-Object { $_.FullName })
if ($Test -and (Test-Path $TestSourceRoot)) {
    $JavaFiles += @(Get-ChildItem -Path $TestSourceRoot -Recurse -File -Filter "*.java" | ForEach-Object { $_.FullName })
}
if ($JavaFiles.Count -eq 0) {
    Write-Error "No Java source files found under $SourceRoot"
    exit 1
}

$RuntimeClasspath = "$OutputDirectory$([System.IO.Path]::PathSeparator)$PdfBoxJar"
if ($Test) {
    $MainClass = "com.aicvscorer.SelfTest"
    $ApplicationArguments = @()
} elseif ($Evaluate) {
    $MainClass = "com.aicvscorer.EvaluationRunner"
    $ApplicationArguments = @($ProjectRoot)
} elseif ($Cost) {
    $MainClass = "com.aicvscorer.CostCalculator"
    $ApplicationArguments = @()
} elseif ($CommandLine) {
    $MainClass = "com.aicvscorer.Main"
    $ApplicationArguments = @("--resume", $Resume, "--job", $JobDescription,
        "--language", $Language, "--job-language", $JobLanguage)
} else {
    $MainClass = "com.aicvscorer.Main"
    $ApplicationArguments = @("--gui")
}

Push-Location $ProjectRoot
try {
    if (Test-Path $OutputDirectory) {
        Remove-Item -LiteralPath $OutputDirectory -Recurse -Force
    }
    New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null

    & javac -g -encoding UTF-8 -classpath $PdfBoxJar -d $OutputDirectory $JavaFiles
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    if ($UseDebugger) {
        & jdb -classpath $RuntimeClasspath $MainClass @ApplicationArguments
    } else {
        & java -classpath $RuntimeClasspath $MainClass @ApplicationArguments
    }
    exit $LASTEXITCODE
}
finally {
    Pop-Location
}
