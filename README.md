# AI Research Assistant

Can a citation point to the right page while the answer overstates the evidence?
This project will measure page retrieval and claim support separately.

## Scope

The default profile exposes the experimental design through a read-only API.
The plan pairs 30 questions across keyword and semantic retrieval, with five
passages per query. The 60 responses are planned observations. The fixture benchmark
appears below. The local profile adds PDF ingestion and passage search.

## Quickstart

Use JDK 21 and Maven 3.9. No database, credentials or model server are required.

```sh
mvn verify
mvn spring-boot:run
```

From another terminal run `curl -fsS http://localhost:8080/api/v1/study-plan`.

```json
{"strategies":["keyword","semantic"],"topK":5,"questions":30,"plannedResponses":60}
```

## Design and verification

The HTTP adapter calls the framework-independent GetStudyPlan input port.
ResearchApplication wires the baseline implementation. The Spring AI BOM
manages future dependency versions and the local profile uses Ollama for embeddings.

StudySmokeTest boots the Spring context and checks the response with MockMvc.
The Verify workflow runs Maven on pushes and pull requests with read-only
repository permissions.

## Local paper search

Use trusted text PDFs only. This single-user demo stores extracted text and
768-dimensional vectors in PostgreSQL. There is no OCR or access control.
Keep the service on loopback. Start with a new database volume and retain
the generated password locally for subsequent runs.

```sh
export DB_PASSWORD=$(openssl rand -hex 24)
docker compose up -d
docker compose exec ollama ollama pull nomic-embed-text
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

In another terminal, replace the file path and use the returned paper UUID.

```sh
base=http://localhost:8080/api/v1/papers
curl -f -F file=@paper.pdf "$base"
id=REPLACE_WITH_UUID
curl -G "$base/$id/search" --data-urlencode "q=sample size" -d strategy=semantic
curl -G "$base/$id/search" --data-urlencode "q=sample size" -d strategy=keyword
```

Each upload gets a fresh UUID. Files are limited to 5 MiB, 100 pages and
250 passages of up to 1,200 UTF-16 units. Each result includes a one-based
page and zero-based document ordinal. English full-text rank and cosine
similarity use different scales. Compare ranks within each method.

## Ask and compare

Use the local profile described above. Pull the local chat model once with
`docker compose exec ollama ollama pull qwen2.5:3b`. Upload two papers and
replace the sample IDs with the UUIDs returned by the upload endpoint.

```sh
api=http://localhost:8080/api/v1
curl -fsS "$api/ask" -H 'Content-Type: application/json' -d '{
  "papers":["00000000-0000-0000-0000-000000000001"],
  "question":"How many participants completed the study?",
  "strategy":"semantic"
}'
curl -fsS "$api/compare" -H 'Content-Type: application/json' -d '{
  "papers":["00000000-0000-0000-0000-000000000001",
            "00000000-0000-0000-0000-000000000002"],
  "question":"Compare the sample sizes and eligibility criteria."
}'
```

Ask accepts one paper. Compare accepts two or three distinct papers.
Questions are limited to 500 characters. Each paper contributes up to five
passages via semantic retrieval (default) or keyword retrieval.
The model sees only the question and retrieved passages.

An answered response includes an answer and citations with paper UUID,
one-based page, stored passage ordinal and exact quote. If any paper has
no hits, the service skips generation. Missing citations, malformed model
output and mismatched references produce `insufficient_evidence` with an
empty citation list. A valid quote proves provenance only. Review each
claim against the original text to assess support. Model and database
outages are operational errors. Tests use synthetic passages and scripted
model outputs and do not measure live model quality.

## Read-only MCP tools

Start the local profile and database as above. Connect an MCP client using
HTTP SSE at `http://127.0.0.1:8080/sse`. The server advertises the message
endpoint `/mcp/message`. Initialize, list tools, then call either tool with
an uploaded paper UUID.

| Tool | Additional argument | Result |
| --- | --- | --- |
| search_paper | query, 1–500 characters | Up to five semantic hits |
| lookup_page | page, integer 1–100 | Extracted text, capped at 12,000 characters, and a truncation flag |

For model-assisted routing, pull the chat model described above and replace
the UUID in this example with the upload receipt.

```sh
curl -fsS http://localhost:8080/api/v1/tools -H 'Content-Type: application/json' -d '{
  "paper":"00000000-0000-0000-0000-000000000001",
  "question":"Read page 2"
}'
```

The Spring AI adapter discovers tools through a loopback MCP client.
It disables automatic tool execution and allows one model turn and at
most one invocation. A missing, multiple, unknown or cross-paper tool
selection returns HTTP 422. The result contains the tool name and raw
evidence. The MCP request timeout is 15 seconds. Direct MCP access is
unauthenticated and intended only for a trusted local machine.

Run `mvn -Dtest=PaperMcpTest test` to exercise real HTTP SSE sessions with
a fixture-backed store and scripted model responses.

## Architecture

1. PDFBox extracts page text. The upload adapter assigns a UUID and a stable passage ordinal within the upload.
2. PassageStore embeds passages before inserting them in one transaction. PostgreSQL ranks each selected paper by English text search or pgvector cosine distance.
3. EvidenceService passes retrieved text to the chat adapter and verifies document, page, ordinal mapping and verbatim excerpts. ToolController separately exposes bounded, read-only MCP routing.

## Reproduce the synthetic evaluation

Use Python 3.11+, JDK 21, Maven and Docker Compose. From the project root:

```sh
python3 -m venv .venv
. .venv/bin/activate
pip install -r evaluation/requirements.txt
export DB_PASSWORD=$(openssl rand -hex 24)
docker compose config --quiet
docker compose up -d db
python evaluation/fixture.py
```

Wait until PostgreSQL accepts connections. In a second terminal with the same DB_PASSWORD run:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dspring-boot.run.arguments=--spring.ai.ollama.base-url=http://127.0.0.1:11435
```

In a third terminal run:

```sh
.venv/bin/python evaluation/evaluate.py > results.jsonl
grep attempted results.jsonl
```

For a live comparison use the normal local profile with both Ollama models pulled and no URL override. Each run uploads two six-page synthetic PDFs. Keep results local. Use a disposable database for evaluation.

The harness pairs 12 direct prompts, six paraphrases, six comparisons and six unanswerable prompts across two strategies. Each row includes retrieved passages and the response for inspection. Recall averages the fraction of target pages found per answerable prompt. Citation precision checks the expected paper, page and literal quote among returned citations. Coverage counts answerable prompts citing all required pages. HTTP failures reduce completion and are excluded from quality averages. Latency covers the answer endpoint including its retrieval, excluding the separate search probe. Positive provider-reported chat token totals appear per request. Missing usage and unmetered cost are null.

## Local verification · 17 December 2026

Maven verify passed 17 tests, including PDF parsing, citation rejection and MCP discovery and invocation over HTTP SSE. One Testcontainers test was skipped because Docker was unavailable. Compose configuration validation passed. The separate API evaluation used native PostgreSQL 17 and pgvector 0.8.0. Compose uses PostgreSQL 16.

| Fixture path | Completed | Recall@5 | Citation precision | Full citation coverage | Correct abstention | Median |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Keyword | 30/30 | 75% | 100% | 18/24 | 6/6 | 11.9 ms |
| Vector | 30/30 | 95.8% | 100% | 18/24 | 6/6 | 14.6 ms |

The HTTP fixture uses hashed words and literal extraction. Both methods missed answers to all six paraphrases. Returning five of six pages makes high recall easy even with tied scores. The measured timings include no neural inference. These results exercise the application wiring and cannot establish model quality, factual entailment or performance on real papers. Token counts and costs were unavailable. See the [run summaries](evaluation/summary.jsonl).
