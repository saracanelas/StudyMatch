# Changelog

This file summarises the main evolution of StudyMatch, one version per sprint.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and
the versions follow [Semantic Versioning](https://semver.org/). The numbers in
brackets are the GitHub issues.

Version 1.0.0 is the first release published on GitHub. Versions 0.1.0 and
0.2.0 were never released or tagged: they only mark the state of the product
at the end of Sprints 1 and 2, so that its evolution can be followed.

## 1.0.0 - 2026-12-18

Sprint 3: automatic group formation, software quality and final release.
Submitted on 2026-12-06, to be presented on 2026-12-21. The performance tests and
the quality report were added after the submission, on 2026-12-18 (see
"Added after the code delivery").

### Added

**Accounts and access**

- Student and teacher login, with access control per profile on the frontend
  and on the backend, using session cookies (#57, #32).
- Every API endpoint protected by profile on the backend (#50).
- Teachers: create, edit and list them, assign them curricular units (#14, #16,
  #54), activate and deactivate them; a deactivated teacher loses their units
  and can no longer be edited (#95).
- Students: create, edit and list them, with the course required (#12, #13,
  #15, #106); activate and deactivate them, with their history kept but hidden
  while inactive (#96); import them from a CSV file, all or nothing, with an
  error for each wrong line (#93).
- Administrators: an administrator can create, edit and delete other
  administrators (#107, #112).
- Administrator overview with the totals of the platform and shortcut cards
  (#102, #94).

**Academic record and student profile**

- Student enrollment in curricular units per academic year, with grades and
  the ECTS-weighted average recalculated on every change (#53).
- Removing a student from a unit makes the enrollment inactive instead of
  deleting it, and the administrator can reactivate it (#83).
- Teachers see the students enrolled in their units and enter or edit their
  grades, by hand or from a CSV file (#97); the administrator sees the same
  enrollments and grades (#100).
- Grades per academic year: when a unit is repeated, the best grade counts.
- Student profile calculated from the academic record (#17); the student sees
  their units and grades in "Minhas UCs" (#101).

**Cold start**

- Initial quiz for the students, which gives each one a profile (#18).
- Cold start group formation: in the first semester, when the students have no
  grades, the teacher chooses the cold start mode and the group size, and the
  groups are formed from the quiz profiles, aiming for varied groups (#19).

**Automatic group formation**

- Group assignments (*trabalhos*) per curricular unit and academic year (#115).
- Group configuration by the teacher: group size and the roles of each group
  (#21).
- Students rank the roles of each assignment by preference (#22).
- Role distribution algorithm: roles are assigned in preference rounds, the
  higher average winning a disputed role, and the students are dealt into the
  groups in a serpentine (#23, #25).
- Groups when the number of students is not a multiple of the group size: the
  number of groups is rounded down, the students left over join a group without
  a role, and the groups are balanced by swapping students of the same role
  (#24).
- The groups formed are saved, the teacher consults them and each student sees
  their group and colleagues, with notifications when something changes (#55).
- The teacher can delete the groups or the configuration of an assignment,
  which opens it again (#104).
- Export of the groups formed to a CSV file (#99).

**Tests and quality**

- Unit tests of the business logic and of the group formation algorithm,
  including limits, the balance of the groups and a timeout (#20, #26, #33).
- Postman collection with every endpoint, automated assertions and a complete
  multi-request workflow, in `docs/testing/postman/`.
- SonarQube Cloud analysis and JaCoCo coverage on every pull request and push
  to `main`.
- Demonstration database dump in `database/`, with test data for every
  profile (#56, #121).

### Changed

- Request and response DTOs in every controller, so that the API never
  returns entities or passwords (#51).
- Editing a course or a teacher, with their units, is a single atomic request
  (#52).
- Redesigned administrator panel: catalogue, students, enrollments and grades
  (#31, #94).
- User-facing messages translated to Portuguese; the code and the technical
  documentation stay in English.
- The development seed (`DataSeeder`) was replaced by the database dump (#121).

### Fixed

- The API returns an error message when a URL value has the wrong type.
- The 6 vulnerabilities reported by `npm audit` in the frontend development
  tools (Vite, ESLint).
- SonarQube Cloud workflow: Maven wrapper cache, download retries and a check
  of the `SONAR_TOKEN` secret.

### Added after the code delivery (2026-12-18)

- JMeter performance tests on 5 read-only endpoints: baseline, load and
  stress until failure, with HTML reports and their analysis, in
  `docs/testing/jmeter/` (#127).
- Software quality report (JaCoCo coverage, SonarQube complexity,
  duplication and maintainability issues, and a team metric) with three
  improvements, in `docs/quality/quality-report.md` (#128):
  - `balanceGroups` split into smaller methods to reduce its nesting, forming
    the same groups;
  - tests for the student CSV import rules, raising `StudentService` to 100%
    branch coverage;
  - the e-mail check of the first administrator rewritten without
    backtracking (SonarQube rule S8786).
- Testing documents renamed from `README.md` to descriptive names
  (`testing-overview.md`, `api-tests-postman.md`,
  `performance-tests-jmeter.md`).

### Known limitations

- The balance of the groups stops when no single swap helps, which is often,
  but not always, the best possible balance; small groups with extreme
  averages may not allow a fixed limit between group averages.
- A student left over joins a group without a role, and placing several
  students left over one at a time is not always the best combination.
- The e-mail check of the first administrator is stricter than the one of the
  platform forms (for example, the forms accept `admin@localhost`).
- The error handling is repeated across the controllers (`try/catch` blocks)
  instead of being centralised.
- On macOS and Linux, a copy of the project made from a ZIP created on Windows
  needs `chmod +x mvnw` before running the Maven wrapper (see the README).

## 0.2.0 - 2026-10-20 (not released)

Sprint 2: administration of courses and curricular units. Submitted on
2026-10-20 and presented on 2026-11-02.

### Added

- Course and curricular unit entities and repositories, with validation (#29).
- API to list, create and edit courses and units, and to associate units with
  courses (#30).
- Administrator entity and login, with a default administrator created on
  startup (#35, #10).
- Administrator menu to manage courses and units, styled with Tailwind CSS
  (#31, #32).
- Use cases (#7) and UML domain model (#8).
- Unit tests for the services, controllers, models and repositories, covering
  each login validation case (#33).

### Changed

- Frontend files, functions and variables renamed to English.
- Service errors handled in the controllers instead of exposing the server
  error message.

## 0.1.0 - 2026-10-12 (not released)

Sprint 1: project foundation. Submitted on 2026-10-12.

### Added

- Initial project structure: Spring Boot backend and React frontend (#3).
- Maven build with the Maven wrapper (#6).
- GitHub Actions continuous integration (#5).
- Development workflow with branches and pull requests (#4).
- System architecture document (#9).
- MySQL database connection (#10).
