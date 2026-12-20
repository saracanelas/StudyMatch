# StudyMatch

StudyMatch is a full-stack platform that helps teachers form student groups for
the assignments of their curricular units. It builds a profile for each student
from their academic record (an ECTS-weighted grade average), the initial quiz
and the roles they prefer, and uses it to form balanced groups. When the students
have no grades yet (first semester), the groups are formed from the quiz profiles
instead (cold start).

## Features

Each of the three profiles has its own area in the platform: the administrator
sets up the courses, units and accounts, the teachers manage their units and
form the groups, and the students build their profile and find their group.
The interface is in Portuguese, while the code and the technical documentation
are in English.

**Administrator**

- overview of the platform (courses, units, teachers, students and assignments);
- courses and curricular units, with units shared between courses;
- teachers: create, edit, assign units, activate and deactivate;
- students: create, edit, enroll in units per academic year, activate and
  deactivate, and import from a CSV file (all or nothing);
- other administrators: create, edit and delete.

**Teacher**

- students of each unit and their grades per academic year, entered by hand or
  imported from a CSV file;
- group assignments (*trabalhos*) per unit and academic year: create, rename
  and archive;
- group configuration of each assignment: group size and roles, or cold start mode;
- group formation by roles (balanced grade averages) or by quiz profiles (cold
  start), then saving and consulting the groups formed; deleting the groups or
  the configuration opens the assignment again.

**Student**

- "Minhas UCs": the units and grades, where the best grade of a repeated unit counts;
- the initial quiz, which gives the student's profile;
- ranking the roles of each assignment configured by roles;
- the group of each assignment, and notifications when something changes.

## Technologies

- **Backend:** Java 21, Spring Boot 3 (Web, Data JPA, Validation, Security with
  session cookies), MySQL 8; tests with JUnit 5, Spring Boot Test and H2;
  coverage with JaCoCo.
- **Frontend:** React 19, React Router, Vite and Tailwind CSS; ESLint.
- **Quality:** GitHub Actions (backend tests and frontend build on every pull
  request), SonarQube Cloud analysis and a Postman collection for the API.

## Project Structure

```text
backend/    Spring Boot API (controller, service, repository, model, dto, security)
frontend/   React application (pages, components, API calls)
database/   demonstration database dump
docs/       architecture, use cases, algorithms, workflow and API tests
.github/    CI and SonarQube Cloud workflows
```

## Requirements

Before running the project, install:

- Java 21 or later;
- Node.js 22 or later and npm (the CI uses Node.js 24);
- MySQL 8 or a compatible MySQL server.

## Quick Start (demonstration data)

The fastest way to try the platform, with the demonstration data already
loaded. Each step is explained in more detail in the sections below.

1. **Import the demonstration database** (see
   [Demonstration Data](#demonstration-data-database-dump)), from the project
   root. Use your MySQL user, and each command asks for its password:

   ```bash
   mysql -u root -p -e "DROP DATABASE IF EXISTS studymatch;"
   mysql -u root -p -e "source database/studymatch-dump.sql"
   ```

2. **Start the backend** in a terminal, with your MySQL user and password
   (see [Configuration](#configuration)):

   On Windows (PowerShell):

   ```powershell
   cd backend
   $env:DB_USERNAME="root"
   $env:DB_PASSWORD="your_mysql_password"
   .\mvnw.cmd spring-boot:run
   ```

   On macOS or Linux:

   ```bash
   cd backend
   export DB_USERNAME=root
   export DB_PASSWORD=your_mysql_password
   ./mvnw spring-boot:run
   ```

3. **Start the frontend** in a second terminal:

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

4. **Open** `http://localhost:5173` and log in as `admin@studymatch.pt` with the
   password `Passwordteste123` (other accounts in
   [Demonstration Data](#demonstration-data-database-dump)).

## Configuration

The backend reads its database and administrator configuration from
**environment variables**. They are set in the terminal before starting the
backend, in the same terminal. There is no configuration file to edit, and a
`.env` file is not read.

| Variable | Required | Meaning |
|---|---|---|
| `DB_USERNAME` | Yes | MySQL user |
| `DB_PASSWORD` | Yes | Password of that MySQL user |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | Only for a new installation | First administrator, see [First Administrator](#first-administrator) |

On Windows (PowerShell):

```powershell
$env:DB_USERNAME="your_mysql_username"
$env:DB_PASSWORD="your_mysql_password"
```

On macOS or Linux:

```bash
export DB_USERNAME=your_mysql_username
export DB_PASSWORD=your_mysql_password
```

These commands only last while the terminal is open: in a new terminal, set the
variables again before starting the backend. If they are missing or wrong, the
backend does not start, and the error in its log names the missing variable or
says that MySQL refused the access. The frontend does not need them.

The application uses the `studymatch` MySQL database. The database is created
automatically if it does not already exist, provided that the MySQL user has the
required permissions.

Passwords and other credentials must not be committed to the repository.

Sessions expire after 30 minutes of inactivity. The session cookie is
`HttpOnly` and `SameSite=Lax`; in production, behind HTTPS, also set
`server.servlet.session.cookie.secure=true`.

## First Administrator

When the backend starts and the database has no administrator at all, it creates
the first one from these environment variables, set like the database ones
(see [Configuration](#configuration)), before starting the backend:

On Windows (PowerShell):

```powershell
$env:ADMIN_EMAIL="the_administrator_email"
$env:ADMIN_PASSWORD="a_password_with_at_least_8_characters"
$env:ADMIN_NAME="Administrador"   # optional, "Administrador" by default
```

On macOS or Linux:

```bash
export ADMIN_EMAIL=the_administrator_email
export ADMIN_PASSWORD=a_password_with_at_least_8_characters
export ADMIN_NAME=Administrador   # optional, "Administrador" by default
```

- They are only used while there is no administrator. Once one exists, the
  administrators are managed in the platform, and an administrator deleted there
  is not created again on the next start.
- The e-mail and the password follow the same rules as in the platform: the
  e-mail must be valid and not used by a teacher or a student, and the password
  must have at least 8 characters. If they break them, the backend does not start
  and the log says what to fix.
- If they are not set and there is no administrator, the backend starts anyway,
  creates no administrator and logs a warning explaining how to create the first one.

There are no default credentials: a new installation always chooses its own.
When you import the demonstration data (below), the administrator already exists,
so these variables are not needed.

## Running the Application

### Start the Backend

First set `DB_USERNAME` and `DB_PASSWORD` in the same terminal (see
[Configuration](#configuration)).

On Windows:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

On macOS or Linux:

```bash
cd backend
./mvnw spring-boot:run
```

If `./mvnw` fails with "Permission denied" (for example, in a copy extracted
from a ZIP made on Windows, which loses the executable permission), run
`chmod +x mvnw` once in the `backend` directory.

The API will be available at `http://localhost:8080`.

### Start the Frontend

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

The frontend will normally be available at `http://localhost:5173`.

### Demonstration Data (database dump)

To try the platform by hand, import the demonstration database from
`database/studymatch-dump.sql`, from the project root. This replaces any
`studymatch` database you already have, so its data is lost. Replace `root` with
your MySQL user (the same as `DB_USERNAME`). Each command asks for its password:

```bash
mysql -u root -p -e "DROP DATABASE IF EXISTS studymatch;"
mysql -u root -p -e "source database/studymatch-dump.sql"
```

On Windows, the `mysql` command is often not found, because the MySQL installer
does not add it to the `PATH`. Either use its full path, for example
`& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p -e "..."`
in PowerShell (the folder depends on the version installed), or import the file
in MySQL Workbench: **Server → Data Import → Import from Self-Contained File**,
choose `database/studymatch-dump.sql` and click **Start Import** (the file
creates the `studymatch` database itself, so no target schema is needed).

Then start the backend as usual and log in with any of these accounts. They all
use the password `Passwordteste123`:

- administrator: `admin@studymatch.pt`;
- teachers: `ana.ribeiro@studymatch.pt`, `bruno.costa@studymatch.pt`,
  `carla.mendes@studymatch.pt`, `diogo.faria@studymatch.pt`,
  `eva.marques@studymatch.pt`, `filipe.nogueira@studymatch.pt`,
  `helena.pinto@studymatch.pt` and `isabel.rocha@studymatch.pt`;
- students: `a2026001@alunos.studymatch.pt` to `a2026120@alunos.studymatch.pt`.

The dump has 4 courses (Engenharia Informática, Engenharia e Gestão Industrial,
Gestão and Direito), 16 curricular units, 9 teachers and 120 students, with quiz
answers, grades and group assignments in two academic years: 2026/27 (current)
and 2025/26 (archived). It includes the cases worth trying on purpose:

- open assignments in every unit, a second assignment with another group size,
  cold start assignments and assignments whose groups are already formed;
- archived assignments of 2025/26 with their groups;
- students with no grades yet (cold start), only 20s or only 0s, students who
  never answered the quiz or never ranked the roles, and a role ("Líder" in ES)
  far more students want than there are places for;
- students taking units of another course;
- repeated units, where the best grade counts: a student who improves, one whose
  new grade is worse and one who has no new grade yet;
- a deactivated teacher (`goncalo.teixeira@studymatch.pt`) and a deactivated
  student (`a2026119@alunos.studymatch.pt`), who cannot log in, and students
  removed from a unit.

The dump is for demonstration and evaluation only: its accounts share a
well-known password. A real installation starts with an empty database and gets
its first administrator from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.

## Build and Test

### Backend

The Maven Wrapper allows the backend to be built without requiring a global
Maven installation.

On Windows:

```powershell
cd backend
.\mvnw.cmd clean verify
```

On macOS or Linux:

```bash
cd backend
./mvnw clean verify
```

The backend tests use JUnit 5 and Spring Boot Test, with an in-memory H2
database, so they do not need MySQL. JaCoCo writes the coverage report to
`backend/target/site/jacoco/index.html`.

### Frontend

```bash
cd frontend
npm run lint
npm run build
```

### API Tests (Postman)

[`docs/testing/postman`](docs/testing/postman/api-tests-postman.md) has a Postman collection
with every endpoint, its tests and a report of the last run
(`api-tests-report.html`). It logs in with the credentials of an existing
administrator, for example the one of the demonstration data.

### Performance Tests (JMeter)

[`docs/testing/jmeter`](docs/testing/jmeter/performance-tests-jmeter.md) has the Apache JMeter test
plan, the baseline, load and stress (until failure) test results, with HTML
reports, and their analysis.
Added after the code delivery of 2026-12-06.

### Continuous Integration

- **CI** (`.github/workflows/ci.yml`): on every pull request to `main`, runs the
  backend tests with coverage and builds the frontend.
- **SonarQube** (`.github/workflows/sonarqube-cloud-manual.yml`): on every pull
  request and push to `main`, runs the tests and sends the analysis and the
  JaCoCo coverage to SonarQube Cloud. It needs the `SONAR_TOKEN` repository secret.

## Project Documentation

- [`docs/architecture.md`](docs/architecture.md) - system architecture;
- [`docs/usecases.md`](docs/usecases.md) - use cases;
- [`docs/role-distribution.md`](docs/role-distribution.md) - group formation by
  roles and saving the groups;
- [`docs/cold-start-groups.md`](docs/cold-start-groups.md) - group formation from
  the quiz profiles (cold start);
- [`docs/group-assignments.md`](docs/group-assignments.md) - group assignments
  per academic year and their states;
- [`docs/grades.md`](docs/grades.md) - grades per academic year, best grade and
  grades import;
- [`docs/testing/testing-overview.md`](docs/testing/testing-overview.md) - testing overview: unit
  tests, API tests with Postman and performance tests with JMeter;
- [`docs/quality/quality-report.md`](docs/quality/quality-report.md) - software quality report and improvements:
  JaCoCo coverage, SonarQube complexity, duplication and maintainability issues;
- [`docs/workflow.md`](docs/workflow.md) - GitHub development workflow;
- [`CHANGELOG.md`](CHANGELOG.md) - main evolution of the product, one version
  per sprint.

## Academic Context

StudyMatch was developed as part of the Software Quality project, over three
sprints, following the workflow in [`docs/workflow.md`](docs/workflow.md): one
issue per task, a branch per issue and a reviewed pull request before every merge
to `main`.
