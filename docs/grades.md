# Grades per academic year

The grades of the students live in `StudentCurricularUnit` (table `student_cu`): one enrollment of a student in a
curricular unit **per academic year** (unique by student, unit and year), with the grade from 0 to 20 or empty.
The academic year is written `"2026/27"` and starts on 1 September (`AcademicYears`, see
[group-assignments.md](group-assignments.md)).

## A student who takes a unit again

A student who failed a unit (or wants to improve the grade) is enrolled in it again in another academic year. The
old enrollment and its grade are kept, and **the best grade is the one that counts**:

| Ana in SQ (6 ECTS) | Grade |
|---|---|
| 2025/26 | 7 |
| 2026/27 | 14 |

With AA (6 ECTS) graded 12, Ana's average is (14 x 6 + 12 x 6) / 12 = **13**: SQ counts once, with the 14.
A later, lower grade does not replace the best one.

`GradeAverageService.bestPerUnit` keeps one enrollment per unit (the best grade; with the same grade, the most
recent year; a unit never graded keeps its latest enrollment). It is used for:

- the ECTS-weighted grade average stored in the student;
- "Minhas UCs" (`GET /api/students/{studentNumber}/grades`): one line per unit, with the best grade and its year;
- the student profile used to form the groups.

## Who does what

| Who | What |
|---|---|
| Administrator | enrolls students in units (always in the current year; 409 if already enrolled this year) and reads the grades |
| Teacher of the unit | registers or changes the grades, one by one or from a CSV file |
| Student | reads their own grades in "Minhas UCs" |

## Importing grades from a CSV file

`POST /api/units/{idUnit}/grades/import` (only the teacher of the unit):

```json
{ "grades": [{ "line": 2, "numberStudent": "2024001", "grade": 15.5 }] }
```

- The grades are for the enrollments of the **current academic year**; a grade the student already had this year
  is replaced.
- **All or nothing**: if any line is invalid, no grade changes and the answer is 400 with every invalid line:
  `{ "error": "Nenhuma nota foi registada: …", "errors": [{ "line": 3, "message": "…" }] }`. A line is invalid
  when it has no student number, repeats a student, has no grade, has a grade outside 0-20 or names a student
  who is not enrolled in the unit this year.
- 200 with `{ "imported": n }` when every line is valid; the averages of the students are recalculated.
- 400 for a file without grades or with more than 500; 404 for a unit that does not exist.

In the frontend ("Alunos e notas"), the teacher downloads a file with the students enrolled this year (`numero;
nome;nota`, the grade written with a comma, e.g. `15,5`), fills in the grades and loads it. The page checks every
line first and only lets the import go ahead when there are no errors; other columns, such as `nome`, are ignored.
The page also has an "Ano letivo" filter to see the enrollments of earlier years.
