#!/usr/bin/env bash
set -eo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SOURCE_ROOT="$ROOT_DIR/backend/src/main/java"
TEST_SOURCE_ROOT="$ROOT_DIR/backend/src/test/java"
OUTPUT_DIR="$ROOT_DIR/backend/out"
LIB_DIR="$ROOT_DIR/libs"
PDFBOX_JAR="$LIB_DIR/pdfbox-app-3.0.8.jar"
PDFBOX_URL="https://repo.maven.apache.org/maven2/org/apache/pdfbox/pdfbox-app/3.0.8/pdfbox-app-3.0.8.jar"
EXPECTED_SHA512="768847238f683568507bf73570a2b6fedcbe58b25c7b4f97fba536ba110b290fe96ba065aed58629d41fb94857d76bc1978c2f31d294b553c69f287f71ee9600"

usage() {
    cat <<'EOF'
AI CV Scorer launcher (JDK 21+, Ollama local by default)

Usage:
  bash run.sh [mode] [options]

Modes:
  (no mode)       Launch Swing UI
  -CommandLine    Run CLI analysis
  -Test           Run offline regression tests
  -Evaluate       Run the synthetic model evaluation
  -Cost           Run the token cost calculator
  -UseDebugger    Launch the selected mode in jdb
  -Help           Show this help

CLI options:
  -Resume PATH
  -JobDescription PATH
  -Language English|Turkish
  -JobLanguage English|Turkish

Examples:
  bash run.sh
  bash run.sh -Test
  bash run.sh -CommandLine -Resume data/samples/resume-tr.txt \
    -JobDescription data/samples/job-description.txt -Language Turkish -JobLanguage English
EOF
}

MODE="gui"
DEBUG=0
RESUME="data/samples/resume.txt"
JOB_DESCRIPTION="data/samples/job-description.txt"
LANGUAGE="English"
JOB_LANGUAGE="English"

while (($#)); do
    case "$1" in
        -CommandLine) MODE="cli"; shift ;;
        -Test) MODE="test"; shift ;;
        -Evaluate) MODE="evaluate"; shift ;;
        -Cost) MODE="cost"; shift ;;
        -UseDebugger) DEBUG=1; shift ;;
        -Help|-h|--help) usage; exit 0 ;;
        -Resume|-JobDescription|-Language|-JobLanguage)
            option="$1"
            if (($# < 2)); then
                printf 'Missing value for %s\n' "$option" >&2
                usage >&2
                exit 2
            fi
            value="$2"
            case "$option" in
                -Resume) RESUME="$value" ;;
                -JobDescription) JOB_DESCRIPTION="$value" ;;
                -Language) LANGUAGE="$value" ;;
                -JobLanguage) JOB_LANGUAGE="$value" ;;
            esac
            shift 2
            ;;
        *)
            printf 'Unknown option: %s\n' "$1" >&2
            usage >&2
            exit 2
            ;;
    esac
done

if ! command -v javac >/dev/null 2>&1 || ! command -v java >/dev/null 2>&1; then
    echo "JDK 21 was not found. Install JDK 21 and ensure java/javac are on PATH." >&2
    exit 1
fi
JAVAC_VERSION="$(javac -version 2>&1 | awk '{print $2}')"
JAVAC_MAJOR="${JAVAC_VERSION%%.*}"
if [[ ! "$JAVAC_MAJOR" =~ ^[0-9]+$ ]] || ((JAVAC_MAJOR < 21)); then
    printf 'JDK 21 or newer is required; found javac %s.\n' "$JAVAC_VERSION" >&2
    exit 1
fi
JAVA_VERSION="$(java -version 2>&1 | awk -F '"' '/version/ {print $2; exit}')"
JAVA_MAJOR="${JAVA_VERSION%%.*}"
if [[ ! "$JAVA_MAJOR" =~ ^[0-9]+$ ]] || ((JAVA_MAJOR < 21)); then
    printf 'Java 21 or newer is required at runtime; found java %s.\n' "$JAVA_VERSION" >&2
    exit 1
fi
if ((DEBUG)) && ! command -v jdb >/dev/null 2>&1; then
    echo "jdb was not found. Install a full JDK 21 and ensure jdb is on PATH." >&2
    exit 1
fi

mkdir -p "$LIB_DIR" "$OUTPUT_DIR"
if [[ ! -f "$PDFBOX_JAR" ]]; then
    if ! command -v curl >/dev/null 2>&1; then
        echo "curl is required for the one-time PDFBox download." >&2
        exit 1
    fi
    echo "Downloading Apache PDFBox 3.0.8 (one-time setup)..."
    curl --fail --location --retry 2 --silent --show-error "$PDFBOX_URL" --output "$PDFBOX_JAR"
fi

if command -v sha512sum >/dev/null 2>&1; then
    ACTUAL_SHA512="$(sha512sum "$PDFBOX_JAR" | awk '{print $1}')"
elif command -v shasum >/dev/null 2>&1; then
    ACTUAL_SHA512="$(shasum -a 512 "$PDFBOX_JAR" | awk '{print $1}')"
else
    echo "sha512sum or shasum is required to verify the PDFBox download." >&2
    exit 1
fi
if [[ "$ACTUAL_SHA512" != "$EXPECTED_SHA512" ]]; then
    rm -f "$PDFBOX_JAR"
    echo "PDFBox checksum mismatch; the downloaded library was removed." >&2
    exit 1
fi

JAVA_FILES=()
while IFS= read -r -d '' file; do JAVA_FILES+=("$file"); done < <(find "$SOURCE_ROOT" -type f -name '*.java' -print0)
if [[ "$MODE" == "test" && -d "$TEST_SOURCE_ROOT" ]]; then
    while IFS= read -r -d '' file; do JAVA_FILES+=("$file"); done < <(find "$TEST_SOURCE_ROOT" -type f -name '*.java' -print0)
fi
if ((${#JAVA_FILES[@]} == 0)); then
    echo "No Java sources were found." >&2
    exit 1
fi

MAIN_CLASS="com.aicvscorer.Main"
APP_ARGS=()
case "$MODE" in
    gui) ;;
    cli)
        APP_ARGS=(--resume "$RESUME" --job "$JOB_DESCRIPTION" --language "$LANGUAGE" --job-language "$JOB_LANGUAGE")
        ;;
    test)
        MAIN_CLASS="com.aicvscorer.SelfTest"
        ;;
    evaluate)
        MAIN_CLASS="com.aicvscorer.EvaluationRunner"
        APP_ARGS=("$ROOT_DIR")
        ;;
    cost)
        MAIN_CLASS="com.aicvscorer.CostCalculator"
        ;;
esac

cd "$ROOT_DIR"
rm -rf "$OUTPUT_DIR"
mkdir -p "$OUTPUT_DIR"
javac -g -encoding UTF-8 -classpath "$PDFBOX_JAR" -d "$OUTPUT_DIR" "${JAVA_FILES[@]}"
RUNTIME_CLASSPATH="$OUTPUT_DIR:$PDFBOX_JAR"
if ((DEBUG)); then
    exec jdb -classpath "$RUNTIME_CLASSPATH" "$MAIN_CLASS" "${APP_ARGS[@]}"
else
    exec java -classpath "$RUNTIME_CLASSPATH" "$MAIN_CLASS" "${APP_ARGS[@]}"
fi
