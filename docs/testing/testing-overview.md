# Testing

StudyMatch is tested at three levels. Each tool has its own folder with the files
and a document that explains how to run it.

| Level | Tool | Where | What it covers |
|---|---|---|---|
| Unit and integration | JUnit 5, Spring Boot Test, JaCoCo | `backend/src/test` | Services, algorithms, controllers and security, with an in-memory H2 database. Run with `mvnw clean verify` (see `README.md` at the project root) |
| API | Postman | [`postman/`](postman/api-tests-postman.md) | Every endpoint, with automated assertions and a complete workflow across the three roles |
| Performance | Apache JMeter | [`jmeter/`](jmeter/performance-tests-jmeter.md) | Baseline, load and stress (until failure) tests of five read-only endpoints, with analysis (added after the code delivery of 2026-12-06) |

```
docs/testing/
├── testing-overview.md                        this file
├── postman/
│   ├── api-tests-postman.md                   how to import and run the collection
│   ├── StudyMatch.postman_collection.json     collection with every endpoint and its tests
│   ├── StudyMatch-local.postman_environment.json
│   ├── generate-collection.js                 generates the collection
│   └── api-tests-report.html                  report of the last run
└── jmeter/
    ├── performance-tests-jmeter.md            operations, how to run, results and analysis
    ├── StudyMatch.jmx                         test plan
    └── results/
        ├── baseline/                          results.jtl + report/index.html
        ├── load/                              results.jtl + report/index.html
        └── stress/                            summary.csv + report-3200-users/index.html
```
