# Architecture

![Architecture](architecture.png)

StudyMatch has three layers: a React single-page application, a REST API in Spring Boot and a MySQL database.

## Frontend

React 19 with React Router, Tailwind CSS and Vite (`frontend/`). Each profile has its own area after the login
(`/admin`, `/teacher` and `/student`), protected by `PrivateRoute`. The pages call the API under `/api`; in
development the Vite server forwards those requests to `http://localhost:8080`, so the browser sees a single
origin and no CORS configuration is needed.

## Backend

Spring Boot 3 on Java 21 (`backend/`), in the usual layers:

| Package | Role |
|---|---|
| `controller` | REST endpoints, request validation and the error responses (`ApiErrorHandler`, `ValidationErrorHandler`) |
| `service` | business rules, including the group formation algorithms (`RoleDistributionAlgorithm`, `ColdStartAlgorithm`), which do not touch the database and are tested on their own |
| `repository` | Spring Data JPA repositories |
| `model` | JPA entities |
| `dto` | request and response objects. Every request body is a DTO, so a client can only send the fields it is allowed to change. Most responses are DTOs too, but the student, enrollment and notification endpoints still return the entities, with the password and the calculated fields kept out of the JSON by Jackson annotations (`@JsonIgnore`, `@JsonIgnoreProperties`) |
| `security` | session login, access rules per profile (`AccessControl`) and blocking deactivated accounts (`InactiveAccountFilter`) |

**Security:** the login (`AuthController`) checks the password with BCrypt and opens an HTTP session (cookie
`JSESSIONID`, `HttpOnly`, `SameSite=Lax`, 30 minutes of inactivity). Each endpoint states who may call it with
`@PreAuthorize`, for example the groups of an assignment can only be formed by a teacher of its unit, while
an administrator can also see and delete them. The user's identity always comes from the session, never from
the request.

## Database

MySQL 8 through JPA/Hibernate. The schema is created and updated from the entities (`ddl-auto=update`). The tests
use an in-memory H2 database instead. The main entities:

- `Admin`, `Teacher` and `Student` (the three profiles);
- `Course` and `CurricularUnit` (a unit can belong to several courses and have several teachers);
- `UnitEnrollment` and `StudentCurricularUnit` (a student's enrollment in a unit and their grade, both per academic
  year);
- `QuizResult` (the initial quiz profile) and `RolePreference` (the roles a student ranked);
- `GroupAssignment`, `GroupConfiguration`, `Group` and `StudentGroup` (the assignments of a unit, their
  configuration and the groups formed);
- `Notification` (messages for the students).

[`domain-model.png`](domain-model.png) is the domain model drawn at the start of the project. The implementation
grew from it: the quiz became `QuizResult` and `RolePreference`, and group assignments, academic years and
notifications were added later.
