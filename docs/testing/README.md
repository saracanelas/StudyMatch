# Testing

StudyMatch is tested at three levels. Each tool has its own folder with the files
and a README that explains how to run it.

| Level | Tool | Where | What it covers |
|---|---|---|---|
| Unit and integration | JUnit 5, Spring Boot Test, JaCoCo | `backend/src/test` | Services, algorithms, controllers and security, with an in-memory H2 database. Run with `mvnw clean verify` (see the main README) |
| API | Postman | [`postman/`](postman/README.md) | Every endpoint, with automated assertions and a complete workflow across the three roles |
| Performance | Apache JMeter | [`jmeter/`](jmeter/README.md) | Baseline, load and stress (until failure) tests of five read-only endpoints, with analysis (added after the code delivery of 2026-12-06) |

```
docs/testing/
├── README.md                                  this file
├── postman/
│   ├── README.md                              how to import and run the collection
│   ├── StudyMatch.postman_collection.json     collection with every endpoint and its tests
│   ├── StudyMatch-local.postman_environment.json
│   ├── generate-collection.js                 generates the collection
│   └── relatorio-testes.html                  report of the last run
└── jmeter/
    ├── README.md                              operations, how to run, results and analysis
    ├── StudyMatch.jmx                         test plan
    └── results/
        ├── baseline/                          results.jtl + report/index.html
        ├── load/                              results.jtl + report/index.html
        └── stress/                            summary.csv + report-3200-users/index.html
```
