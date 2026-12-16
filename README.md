# AI Research Assistant

Can a citation point to the right page while the answer overstates the evidence?
This project will measure page retrieval and claim support separately.

## Scope

The default profile exposes the experimental design through a read-only API.
The plan pairs 30 questions across keyword and semantic retrieval, with five
passages per query. The 60 responses are planned observations. No benchmark
has run yet. The local profile adds PDF ingestion and passage search.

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
