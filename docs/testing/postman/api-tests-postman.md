# API Tests with Postman

| File | Contents |
|---|---|
| `StudyMatch.postman_collection.json` | Collection with every endpoint, descriptions, response examples and tests |
| `StudyMatch-local.postman_environment.json` | Environment: `baseUrl` (http://localhost:8080) and the credentials of the demonstration data administrator |
| `generate-collection.js` | Generates the collection from the list of endpoints |
| `relatorio-testes.html` | Report of the last run of the collection (see below) |

## Running the Tests in Postman
1. Start the backend.
2. In Postman: **Import** → choose both `.json` files.
3. Select the **StudyMatch - local** environment (top right corner).
4. In the **StudyMatch API** collection → **Run** → **Run StudyMatch API**, without changing the order.

The requests depend on each other (the ids created are kept in collection variables), so the collection must be
run as a whole and in order. Each run uses new codes and e-mails, so it can be repeated.

The API uses sessions (cookie `JSESSIONID`) with three profiles: administrator, teacher and student. The
collection logs in as administrator with the environment credentials (`adminEmail`, `adminPassword`) and creates
the teacher and student accounts it uses, with a test password generated on each run.

The backend no longer creates a default administrator: the first one is only created if the database has none and
the `ADMIN_EMAIL` and `ADMIN_PASSWORD` variables are set (see the `README.md` at the project root). The values of
`adminEmail` and `adminPassword` in the environment must be those of an administrator that exists in the database.

**Warning:** running the collection against the backend connected to MySQL (for example, with the demonstration
data) creates test data in that database (unit, course, teachers, students and assignments with "Postman" or
"Teste" in the name).

## Report of the Last Run
`relatorio-testes.html` is the report generated automatically by the last run of the whole collection: 165
requests, 504 assertions, 0 failed. It was not written by hand; it is only the record of that run, as evidence
that every test passed.

The brief asks for the collection with its assertions and the complete workflow, not for the report. Unlike the
performance tests, the result does not depend on the machine (each test passes or fails), so any run of the
collection should give the same result.

## Generating the Documentation
In the collection → **View documentation**. To share it: **Publish** (public link) or share the workspace.

## Adding or Changing Endpoints
Edit the `FOLDERS` list in `generate-collection.js`, run `node docs/testing/postman/generate-collection.js`
and import the collection into Postman again (it replaces the previous one).
