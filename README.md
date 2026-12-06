# StudyMatch

StudyMatch is a full-stack platform being developed to support the formation of
student groups using academic information, competencies and other relevant
profile data. The long-term objective is to create meaningful student profiles
and use them to support fairer and more effective group formation.


## Requirements

Before running the project, install:

- Java 21 or later;
- Node.js and npm;
- MySQL 8 or a compatible MySQL server.

## Configuration

The backend uses environment variables for database and administrator
configuration.

From the `backend` directory, configure:

```text
DB_USERNAME=your_mysql_username
DB_PASSWORD=your_mysql_password
```

The application uses the `studymatch` MySQL database. The database is created
automatically if it does not already exist, provided that the MySQL user has the
required permissions.

Passwords and other credentials must not be committed to the repository.

## Note

During the development phase we have it configured so that if there is no
Admin currently at the database, a user Admin is created with the following 
credentials.

```text
ADMIN_NAME=Administrador
ADMIN_EMAIL=admin@studymatch.pt
ADMIN_PASSWORD=Passwordteste123
```


## Running the Application

### Start the Backend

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

The API will be available at `http://localhost:8080`.

### Start the Frontend

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

The frontend will normally be available at `http://localhost:5173`.

### Development Test Data (seed)

To try the student profile and the group formation by hand, start the backend with
the Spring profile `dev` and it fills the database with test data: 2 courses
(Engenharia Informática and Engenharia e Gestão Industrial), 7 curricular units,
4 teachers, 34 students with grades, a group configuration for each unit and the
students' role preferences.

The data includes the awkward cases on purpose:

- students with no grades yet (cold start) and students with only 0s or only 20s;
- students who never answered the quiz, so they have no role preferences;
- a role ("Líder" in ES) that far more students want than there are places for;
- units whose number of students does not divide evenly by the group size;
- students taking a unit from another course: some Engenharia e Gestão Industrial
  students also take ES, a unit of Engenharia Informática;
- students who failed a unit last academic year (grade 7) and take it again this year,
  so their average counts the best grade.

On Windows:

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

On macOS or Linux:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

In IntelliJ, set `dev` in the *Active profiles* field of the run configuration
(or the environment variable `SPRING_PROFILES_ACTIVE=dev`).

- The seed only runs with the `dev` profile, never in the tests or in production.
- It runs only once: restarting the application does not duplicate the data.
- If the database already has data with the same codes or e-mails, nothing is
  inserted and the log shows a warning. To load the seed, drop the `studymatch`
  database and start the backend again. Any other database error is also logged
  as a warning, with its cause.
- The seeded students are numbered `2026001` to `2026034`.

## Build and Test

The Maven Wrapper allows the backend to be built without requiring a global
Maven installation.

On Windows:

```powershell
cd backend
.\mvnw.cmd clean test
.\mvnw.cmd clean package
```

On macOS or Linux:

```bash
cd backend
./mvnw clean test
./mvnw clean package
```

The backend tests use JUnit 5 and Spring Boot Test. JaCoCo is configured to
generate a coverage report in `backend/target/site/jacoco`.


## Project Documentation

- [`docs/architecture.md`](docs/architecture.md) - system architecture;
- [`docs/usecases.md`](docs/usecases.md) - use cases;
- [`docs/workflow.md`](docs/workflow.md) - GitHub development workflow.

## Academic Context

StudyMatch is being developed as part of the Software Quality project. The
product requirements evolve across different sprints. The implementation
should therefore remain modular, testable and flexible enough to support future
student-profile, academic-history and group-formation requirements.
