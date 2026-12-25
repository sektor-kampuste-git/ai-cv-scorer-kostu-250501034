# AI CV Scorer — documented evidence review

A **local-only Java 21 desktop/CLI school prototype**. It compares English or Turkish CV text with a job description, retrieves local terminology references, and asks a locally running Ollama model for structured evidence notes. It does **not** train a model and does **not** make a candidate suitability score, ranking, or hiring decision.

> **Not for real hiring.** "Documented evidence coverage" (Turkish: "Belgelendirilmiş kanıt kapsamı") means only how much of the job description's stated criteria has verifiable evidence in the submitted CV text. Missing CV evidence is not proof that a person lacks a skill. A human must review every result.

## Project owner

- **Student:** Yaman Güngör Mayda
- **University / student ID:** Kocaeli Sağlık ve Teknoloji Üniversitesi / 250501034
- **Team:** Solo student project
- **Responsibilities:** Product scope, architecture, implementation, testing/evaluation, security, and documentation.
- **GitHub:** https://github.com/sektor-kampuste-git/ai-cv-scorer-kostu-250501034

## Current status

- Java 21 Swing UI and CLI; local Ollama is the default provider. Windows uses `run.ps1`; macOS/Linux use `run.sh` (or PowerShell 7 with `run.ps1`).
- English and Turkish prompts, reference folders, CV samples, and job-description samples.
- PDF/TXT text input, lexical RAG, typed JSON validation, deterministic documented-evidence coverage, metadata-only local traces, and 23 local regression tests.
- Recorded development run: `qwen2.5:3b` passed 10/15 synthetic eval fixtures (5/8 adversarial) on 2026-12-24. This is not a human-labeled quality or fairness evaluation; failures are retained in [`data/evaluation/results/latest.json`](data/evaluation/results/latest.json).
- **Deployment:** This project is deliberately local-only. It has no web server or public URL; therefore, the course's public-URL deployment criterion is not met unless the instructor approves a local-demo exception.
- Remaining course evidence: human-labeled evaluation, tested red-team scenarios, CI, verified second-provider run, measured cost table, and demo video. Red-team scenarios are documented but **NOT TESTED**. See [`TESLIM.md`](TESLIM.md).

## Requirements and dependencies

- JDK 21 or newer (`java`, `javac`; `jdb` is optional for debugger mode).
- Ollama installed and running locally. Default model: `qwen2.5:3b`.
- Windows: PowerShell and `run.ps1`. macOS/Linux: Bash and `run.sh`; PowerShell 7 can also run `run.ps1` on those systems.
- Apache PDFBox 3.0.8 as the **only non-JDK library**; it is a standalone JAR used only for PDF text extraction. Both launchers download it once and verify SHA-512. No Maven, Spring, Gradle, or Python runtime is used.

The first setup needs internet access to fetch PDFBox and the Ollama model. Once these are installed, analysis and tests use local resources (the optional OpenAI-compatible adapter is not used by the default setup). Image-only/scanned PDFs, OCR, and DOCX are not supported.

## Run locally

Start Ollama if it is not already running, then pull the default model once:

```text
ollama pull qwen2.5:3b
```

Windows PowerShell:

```powershell
$env:AI_PROVIDER = "ollama"
$env:OLLAMA_BASE_URL = "http://localhost:11434"
$env:OLLAMA_MODEL = "qwen2.5:3b"
.\run.ps1
```

macOS/Linux Bash:

```bash
export AI_PROVIDER=ollama
export OLLAMA_BASE_URL=http://localhost:11434
export OLLAMA_MODEL=qwen2.5:3b
bash ./run.sh
```

The first launch downloads/checks PDFBox into ignored `libs/` and compiles with `javac` into ignored `backend/out/`. In the Swing panel, choose English or Turkish CV/report language and job-description language independently. Load a fictional sample CV or select a PDF/TXT file. The job-description field starts empty; use **Previous sample** / **Next sample** to browse fictional Junior Java, Data Analyst, Sales Operations, and Project Coordinator postings in the selected language, or paste your own text. Click **Analyze** when ready. The report opens in a separate view; **Back to file selection** returns to the inputs while preserving them. Language selections do not translate the input; evidence quotes remain in the CV's original language.

### CLI

Windows PowerShell:

```powershell
.\run.ps1 -CommandLine -Resume "data/samples/resume-tr.txt" -JobDescription "data/samples/job-description.txt" -Language Turkish -JobLanguage English
```

macOS/Linux Bash (`run.sh` is intended for these platforms; macOS was not validated in this environment):

```bash
bash ./run.sh -CommandLine -Resume data/samples/resume-tr.txt -JobDescription data/samples/job-description.txt -Language Turkish -JobLanguage English
```

`-Language` chooses the CV/report language; `-JobLanguage` chooses the job-description language and corresponding RAG folder. Both accept `English` or `Turkish`. GUI and CLI accept UTF-8 TXT or selectable-text PDF. Use synthetic or otherwise approved data only.

### Tests and evaluation

```powershell
.\run.ps1 -Test
.\run.ps1 -Evaluate
```

On macOS/Linux use `bash ./run.sh -Test` and `bash ./run.sh -Evaluate`.

`-Test` compiles and runs 23 checks without calling Ollama or a remote provider. On a fresh checkout, PDFBox must first be downloaded; after that, the tests themselves are network-free. The test suite was run in the current Windows environment; validate `run.sh` on a macOS/Linux machine before claiming those OSes were tested. `-Evaluate` calls the selected local model for up to 15 synthetic fixtures and writes the run result to `data/evaluation/results/latest.json`.

Recorded run (`qwen2.5:3b`, 2026-12-24): 10/15 passed (66.7%), including 5/8 adversarial. Failed cases were E03 (Docker evidence omitted), E08 (Python evidence missed in a CV containing an injection), E09 (criterion label mismatch), E13 (partial Python evidence marked not stated), and E15 (Terraform criterion omitted). Provider/model variability may change results. This is not the rubric's human-labeled eval set. Keep failed cases visible; do not present these numbers as hiring quality or fairness evidence.

### Debugging and cost calculator

```powershell
.\run.ps1 -UseDebugger
.\run.ps1 -Cost
```

On macOS/Linux use `bash ./run.sh -UseDebugger` and `bash ./run.sh -Cost`.

`jdb` must be available from a full JDK. Run the cost calculator with `.\run.ps1 -Cost` on Windows PowerShell or `bash ./run.sh -Cost` on macOS/Linux. It uses assumptions and token rates; it does not measure the computer's electricity or hardware cost. Ollama has no model-token charge, but local compute is not literally cost-free. Replace assumptions with measured values before including a cost claim in the final report.

## Configuration

The launchers do not load `.env` automatically. Local Ollama is the default; no API key is needed.

Windows PowerShell:

```powershell
$env:AI_PROVIDER = "ollama"
$env:OLLAMA_BASE_URL = "http://localhost:11434"
$env:OLLAMA_MODEL = "qwen2.5:3b"
$env:RAG_KNOWLEDGE_BASE_PATH = "data/knowledge-base"
$env:RAG_TOP_K = "3"
```

macOS/Linux Bash:

```bash
export AI_PROVIDER=ollama
export OLLAMA_BASE_URL=http://localhost:11434
export OLLAMA_MODEL=qwen2.5:3b
export RAG_KNOWLEDGE_BASE_PATH=data/knowledge-base
export RAG_TOP_K=3
```

`LLM_MODEL` overrides `OLLAMA_MODEL` for the current process. A larger local model may improve structured responses but needs more memory and can run slower. Select a model already installed in Ollama and rerun tests/evaluation after changing it.

An OpenAI-compatible adapter remains as an **optional extension**, not the default/local runtime. It needs `AI_PROVIDER=openai-compatible`, `LLM_BASE_URL`, `LLM_API_KEY`, and `LLM_MODEL`; CV and job text are then sent to that remote provider. The adapter has not been verified against an external provider in this environment. Never commit a real key; verify the provider's retention, region, and data-processing terms first.

## Architecture and operation

```text
Swing UI or CLI
  ├─ CV/report language + job-description language
  └─ PDF/TXT CV + job-description text
          |
          v
PdfTextExtractor / UTF-8 file reader
          |
          v
CvAnalysisService (orchestration and bilingual prompt)
  ├─ RagIndex: local TF-IDF/cosine retrieval from en/ or tr/
  └─ ChatProvider interface -> OllamaClient by default
          |
          v
AnalysisOutput: JSON/schema/enum/duplicate/evidence validation
          |
          v
Deterministic documented-evidence coverage + area breakdown
          |
          v
Human-reviewed report + metadata-only local JSONL trace
```

1. The user selects languages independently; the CV/report language chooses the prompt and report labels, while the job language chooses the local RAG corpus.
2. PDFBox extracts selectable PDF text; TXT files are decoded as UTF-8.
3. `RagIndex` retrieves up to `RAG_TOP_K` whole `.txt`/`.md` reference files using local TF-IDF/cosine. The job description remains the source of criteria; RAG does not add requirements or train the model.
4. `CvAnalysisService` calls the configured `ChatProvider`. The default `OllamaClient` sends requests to `http://localhost:11434`.
5. `AnalysisOutput` validates the model's JSON, allowed values, size limits, duplicate criteria, protected-attribute handling, and verbatim evidence excerpts. A failed output gets at most one correction attempt; unverifiable evidence is not counted as positive evidence.
6. Java computes weighted documented-evidence coverage deterministically. It is not a skill, candidate-quality, or job-suitability score. A person must review the criteria, quotations, and area assignments.
7. `data/traces.jsonl` records provider/model, time, token metadata, RAG source names, and validation outcome; it is designed not to store CV/job text or keys.

### Extension points

The current project intentionally uses simple boundaries and no framework:

- **New model/provider:** implement `ChatProvider`, then register it in `ProviderFactory`; keep provider-specific HTTP/JSON code out of `CvAnalysisService`.
- **New presentation:** add a separate UI/CLI entry point that calls `CvAnalysisService`; do not move scoring or privacy rules into Swing event handlers.
- **New document format:** add a text-extraction adapter that produces normalized text, then pass it through the existing analysis service. Keep OCR/DOCX optional so local setup stays lightweight.
- **More capable RAG:** replace/abstract `RagIndex` behind a retrieval contract before adding embeddings or a vector database. Keep the corpus, retrieval metric, and source attribution testable independently.
- **More expertise areas:** extend the keyword map and bilingual glossaries, then add offline regression cases for each area. Glossary coverage is terminology support, not validated competence.

## RAG and sample data

`data/knowledge-base/en/` and `data/knowledge-base/tr/` contain separate manually written references. The skill glossary includes technology, sales/business, finance/accounting, education, healthcare, operations/manufacturing, design, HR, and project-work terminology. Retrieval is deliberately small and lexical: no embedding model, vector database, recursive ingestion, chunking, or model training is used. `data/samples/` contains CV/TXT and PDF examples plus sample job descriptions; verify PDF contents and reuse rights before redistribution.

The `florex/resume_corpus` repository was not imported: the inspected copy did not declare a license and its labels are occupations, not CV-to-job evidence or match judgments. Public availability alone is not permission to republish CV data.

## Privacy, security, and governance

- With the default Ollama configuration, model requests stay on the local Ollama service. Selecting the optional remote adapter sends prompt contents to that configured provider.
- CVs, job descriptions, and RAG files are untrusted input. Prompt instructions and validation reduce risks but do not eliminate prompt injection, bias, or hallucination.
- Human review is mandatory. The prototype does not accept/reject, rank, or make hiring decisions. Protected-attribute criteria are routed to `human_review` or excluded from automated coverage.
- CVs may contain personal data. Before any real-data use, assess purpose/legal basis, transparency, minimization, retention/deletion, security, provider processing, and any cross-border transfer under KVKK. This README is not legal advice.
- A real recruitment/selection system that analyzes or evaluates applicants may fall under the EU AI Act employment-related high-risk category in Annex III. The local school prototype is not a legal classification or a basis for real hiring. Recheck the current consolidated regulation and obligations before changing its purpose.

## AI-use declaration

GPT-6 Luna through Zed assisted with Java scaffolding/refactoring, test drafts, configuration, and documentation. The project owner reviewed and ran changes and remains responsible for product scope, implementation, and evaluation decisions. Known limitations include lexical rather than embedding-based retrieval and model-evaluation misses in E03, E08, E09, E13, and E15. **These failures remain disclosed rather than relabeled as successes.**

## Project layout

- `backend/src/main/java/com/aicvscorer/` — Java entry points, Swing UI, provider adapters, analysis service, validator, lexical RAG, PDF extractor, eval runner, and cost calculator
- `backend/src/test/java/com/aicvscorer/SelfTest.java` — 23 local regression tests
- `run.ps1`, `run.sh` — platform-specific launchers sharing PDFBox checksum/setup, `javac` compilation, GUI/CLI/test/eval/cost/debug modes
- `data/samples/` — fictional English/Turkish CV and job-description examples
- `data/knowledge-base/en/`, `data/knowledge-base/tr/` — local bilingual RAG references
- `data/evaluation/` — synthetic development fixtures and recorded results
- `docs/kullanim_senaryosu.md`, `docs/model_karti.md`, `docs/red-team.md` — use case, model limitations, and possible red-team scenarios (**NOT TESTED**)

## Deployment

This project is intentionally configured for **local Java + Ollama**, not a web server. It has no public URL, so the rubric's public-deployment requirement remains unmet unless the instructor explicitly approves a local demo/video alternative. Do not expose this prototype as a public recruitment endpoint.

## Data Examples and Testing Your CVs

- `data/samples/` — English/Turkish CV and job-description examples. The UI can load CVs and `.txt` job descriptions from locations outside this folder. Before redistributing or using any sample PDF, verify its source, contents, and redistribution rights.

## License and attribution

No `LICENSE` file is currently provided. Do not assume permission to redistribute third-party sample documents.
