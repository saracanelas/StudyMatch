# Group assignments (trabalhos) per academic year

A curricular unit can have several group assignments in the same academic year (e.g. "Projeto 1" in
groups of 4 and "Projeto 2" in groups of 2). The group configuration, the role preferences and the saved groups
belong to an assignment, not to the unit, so each assignment has its own groups.

## Academic year

`AcademicYears.current()` gives the academic year of today, written `"2026/27"`. A new year starts on
1 September. The enrollments of the students in the units (`UnitEnrollment`) are per academic year
(unique by unit, student and year), so a student who takes a unit again next year gets a new enrollment.

## States

| State | Meaning |
|---|---|
| `OPEN` | created; the teacher configures it and the students rank their roles |
| `GROUPS_FORMED` | the groups were saved; the preferences can no longer be changed |
| `ARCHIVED` | read only: no configuration, preferences, groups or rename can change |

Deleting the groups or the configuration makes the assignment `OPEN` again. Archiving cannot be undone.
An assignment of a past academic year always counts as `ARCHIVED`, even if it was never archived by hand.

## Rules

- Only the teacher of the unit creates assignments (always in the current year), renames, archives and configures
  them and forms the groups. The teacher and the administrator can delete the configuration and the groups (#104).
- The groups of an assignment are formed with the students actively enrolled in its unit in its academic year.
- The cold start quiz belongs to the student: every cold start assignment uses the profile the student already has.
- A student only sees the assignments of this year, of units they are enrolled in this year, that have a
  configuration and are not archived.
- The notifications name the assignment: `"Projeto 1" da UC ES - Engenharia de Software`.

## Endpoints

| Endpoint | Who | What it does |
|---|---|---|
| `GET /api/units/{idUnit}/assignments?includeArchived=` | teacher of the unit, administrator | assignments of the unit, newest year first; without `includeArchived=true` only the current year's that are not archived |
| `POST /api/units/{idUnit}/assignments` | teacher of the unit | `{ "name" }`: creates an assignment in the current year (201); 409 if the name is already used that year |
| `GET /api/assignments/{id}` | teacher of the unit, administrator, enrolled student | one assignment |
| `PATCH /api/assignments/{id}` | teacher of the unit | `{ "name" }` renames, `{ "status": "ARCHIVED" }` archives; 409 if it is archived |
| `GET /api/students/{studentNumber}/assignments?mode=` | the student | the student's assignments of this year (only `ROLES` ones with `mode=ROLES`) |

The configuration, roles, preferences, distributions and groups moved from `/api/units/{idUnit}/...` to
`/api/assignments/{idAssignment}/...` with the same rules as before.

## Frontend

- Teacher: "Trabalhos" lists the assignments of the current year (state, configuration, number of groups), creates
  them ("Novo trabalho"), renames and archives them (with confirmation) and has an "Arquivados" tab, by year, read
  only. "Configuração" and "Grupos" open the existing pages with the assignment already chosen; those pages choose
  a unit and then an assignment.
- Administrator: the same pages, consulting the assignments of every year, archived included.
- Student: the role preferences and "O meu grupo" pages choose an assignment.
- The CSV of the groups is named after the assignment: `grupos-ES-projeto-1-2026-27.csv`.
