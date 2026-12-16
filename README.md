# AI Research Assistant

Can a citation point to the right page while the answer overstates the evidence?
This project will measure page retrieval and claim support separately.

## Scope

The first milestone exposes the experimental design through a read-only API.
The plan pairs 30 questions across keyword and semantic retrieval, with five
passages per query. The 60 responses are planned observations. No benchmark
has run yet. PDF ingestion, search and model inference are future work.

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
manages future dependency versions without loading a model at startup.

StudySmokeTest boots the Spring context and checks the response with MockMvc.
The Verify workflow runs Maven on pushes and pull requests with read-only
repository permissions.
