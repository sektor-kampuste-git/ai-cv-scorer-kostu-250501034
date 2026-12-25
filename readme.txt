AI CV SCORER — PROJECT SUMMARY

PURPOSE
This is a local Java 21 desktop and command-line prototype. It compares evidence written in an English or Turkish CV with requirements in a job description, then presents the result for human review. It does not train a model, rank applicants, or make hiring decisions. Its coverage value describes documented evidence only; it is not a measure of a person's ability or suitability.

REQUIREMENTS
- JDK 21 or newer (java and javac)
- Ollama installed and running locally
- Default model: qwen2.5:3b (install once with: ollama pull qwen2.5:3b)
- Internet access on first launch to download and checksum-verify Apache PDFBox 3.0.8

RUN
Windows PowerShell:
  .\run.ps1

macOS/Linux Bash:
  bash ./run.sh

The launchers compile the Java sources and start the desktop UI. They also support CLI, test, evaluation, cost-calculator, and debugger modes; see README.md for commands. The scripts are intended for Windows and macOS/Linux, but full end-to-end verification on macOS and Linux has not been recorded.

FEATURES
- Swing UI and CLI
- CV/report language and job-description language can be selected separately (English or Turkish)
- CV input: selectable-text PDF or UTF-8 TXT
- Job description: paste text or load a UTF-8 TXT from a file; sample postings also have previous/next navigation
- Local lexical TF-IDF/cosine retrieval from bilingual reference files
- Structured JSON and evidence validation, with deterministic documented-evidence coverage
- Optional OpenAI-compatible provider adapter; it is not the default and has not been verified against an external provider

VERIFIED AND NOT VERIFIED
- Previous Windows regression-test record: 23/23 passed on 2026-12-25. Tests were not rerun for this readme.txt update.
- Recorded synthetic Ollama evaluation (qwen2.5:3b, 2026-12-24): 10/15 cases passed, including 5/8 adversarial fixtures. This is not a human-labeled evaluation or evidence of hiring quality or fairness. See data/evaluation/results/latest.json.
- RED-TEAM TESTING: NOT PERFORMED. docs/red-team.md lists possible scenarios only; no red-team scenarios were executed.
- Not completed: public web deployment, human-labeled evaluation, CI, external-provider validation, measured real-world cost, legal/privacy review, and verified PDF sample redistribution rights.
- DemoVidUrl.txt contains a URL, but its content and whether it shows the current version have not been verified here.

PRIVACY AND LIMITATIONS
The default Ollama model runs on the local machine. If the optional remote provider is selected, CV and job-description text are sent to that provider. Use synthetic or otherwise approved data only, and review every result. PDF samples are included in data/samples, but their source, personal-data status, and redistribution rights have not been independently verified. Scanned PDFs, OCR, and DOCX are not supported.

For full configuration, architecture, evaluation details, and delivery status, see README.md and TESLIM.md.
