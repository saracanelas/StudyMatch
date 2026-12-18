## Role Distribution (issues #23 and #24)

Splits the students of a curricular unit by the roles of its group configuration, using the
preferences they submitted, and then deals them into groups with similar grade averages.
When the number of students is not a multiple of the group size, the students left over join
existing groups (issue #24). A final step swaps students of the same role between groups to bring
the group averages closer.

Code: `RoleDistributionAlgorithm` (the algorithm, no database) and `RoleDistributionService`
(loads the data and calls it).

This algorithm is meant for units where **every student already has a grade average**. In the first
semester nobody has grades yet: the teacher can then use the cold start mode, which forms the groups from
the profiles of the initial quiz (see `docs/cold-start-groups.md`, issue #19).

**For safety reasons:** a student without an average (or without a `Student` record) is not expected. If it
happens anyway, the algorithm still works instead of failing: that student loses disputed roles to
students with an average, is among the first to be left over (step 0, after the students without
preferences), goes last when their role is dealt into the groups, is left out of their
group's average, and appears in the response with `gradeAverage` (and possibly `nameStudent`) as `null`.
This exists only to guarantee the distribution never breaks; it is not a supported scenario.

### Endpoint

```
GET /api/assignments/{idAssignment}/role-distribution
```

The distribution is **calculated on every request and is not saved**. It is deterministic: the same
data always gives the same result, so it only changes when students, preferences or grades change.

| Status | When |
|--------|------|
| 200 | Distribution returned |
| 400 | The unit has no students |
| 404 | The unit does not exist or has no group configuration |

Response (abridged):

```json
{
  "idUnit": 1,
  "numberOfStudents": 10,
  "groupSize": 4,
  "numberOfGroups": 2,
  "studentsWithoutPreferences": ["2024007"],
  "roles": [
    { "role": "Leader", "capacity": 2,
      "students": [ { "studentNumber": "2024001", "nameStudent": "Ana", "gradeAverage": 17.2,
                      "role": "Leader", "preferenceRank": 1 } ] }
  ],
  "groups": [
    { "groupNumber": 1, "gradeAverage": 14.6, "members": [ ... ] }
  ]
}
```

`preferenceRank` is the position of the role in the student's ranking (1 = first choice), or `null`
when the student did not submit preferences.

Students left over (see step 3) have no role: they appear only in the `members` of their group, with
`role` and `preferenceRank` `null`, and in no list of `roles`.

### Number of groups

`groupSize` is the size chosen by the teacher. Let `full = floor(students / groupSize)` and
`leftovers = students mod groupSize`.

| Case | Groups | Example |
|------|--------|---------|
| `leftovers = 0` | `full` | 20 students in groups of 5 → 4 groups of 5 |
| `0 < leftovers ≤ full` | `full`, and `leftovers` of them get one extra member (step 3) | 52 in groups of 5 → 10 groups: 2 of 6 and 8 of 5 |
| `leftovers > full` | `full + 1`, nobody extra; every student is dealt by the serpentine | 13 in groups of 5 → 3 groups: 5, 4 and 4 |

The last row also covers a unit with fewer students than one group (3 students in groups of 4 → one
group of 3). A unit with no students is refused with a 400 before the algorithm runs. In every case
group sizes differ by at most one.

### Step 0 – Students left over

Only when `0 < leftovers ≤ full`. Before any role is given, the `leftovers` students are set aside:

1. first the students **without preferences**;
2. then, if more are needed, the students with the **lowest grade average** (ties: the higher student number).

Among students without preferences the lowest averages are also chosen first. The other students now
fill the places exactly, through steps 1 and 2. The students set aside are placed in step 3.

### Step 1 – Roles

Each role can take `(times it appears in the configuration) × numberOfGroups` students.
With the configuration `Leader, Developer, Developer, Tester` and 3 groups, `Developer`
takes 6 students and the other roles take 3.

1. Students with preferences are placed **in rounds**: in round 1 everyone asks for their first
   choice; in round 2 the students still without a role ask for their second choice; and so on.
   This maximises the number of students that get their first choice: someone's first choice is
   never lost to someone else's second choice.
2. When a role has fewer places than requests in a round, the student with the **higher grade
   average** wins; ties go to the lower student number.
   This rewards merit when a role is disputed. It does not affect how balanced the groups are:
   that is done in step 2, which spreads every role over all the groups.
3. Students **without preferences** (the ones not set aside in step 0) are placed at the end,
   ordered by student number, each in the role with the most free places (ties: the first role in
   the teacher's order).

Since every ranking contains every role and the total number of places is at least the number of
students, **every student ends up with exactly one role**.

### Step 2 – Groups (serpentine)

For each role, in the teacher's order, its students are sorted by grade average (highest first;
ties by student number) and dealt one per group in rounds
whose direction alternates: group 1 → N, then N → 1, then 1 → N…

The direction keeps alternating **from one role to the next**. Otherwise, with one student per role,
group 1 would get the best student of every role and group N the worst.

Example with roles `A, B` and 3 groups:

| Round | Direction | Group 1 | Group 2 | Group 3 |
|-------|-----------|---------|---------|---------|
| A | 1 → 3 | A 18.0 | A 15.0 | A 12.0 |
| B | 3 → 1 | B 11.0 | B 14.0 | B 17.0 |
| Average | | 14.5 | 14.5 | 14.5 |

When a round has fewer students than groups (a role that is not full), those students go to the
groups that have fewer members so far, so **group sizes never differ by more than one**. A group never
has a role more times than the configuration says (students left over have no role).

### Step 3 – Placing the students left over

Each student left over joins a different group, in a final round whose only aim is to balance the
averages:

- **Role:** none (`null`). Students never see roles, so they do not matter for these students, and
  they never take a role from a student with a higher average.
- **Group:** they are placed best average first. Each goes to the group, among those that have not
  received a student left over yet, whose average **with them in it** is closest to the average of
  all the students of the unit (ties: the lower group number).

Example: roles `A, B`, 5 students, so 2 groups and 1 left over: `x` (9.0), the lowest average.

| | Members after step 2 | Average | Average with `x` | Distance to 13.8 |
|---|---|---|---|---|
| Group 1 | A 18.0, B 13.0 | 15.5 | (18 + 13 + 9) / 3 = 13.33 | 0.47 |
| Group 2 | A 12.0, B 17.0 | 14.5 | (12 + 17 + 9) / 3 = 12.67 | 1.13 |

The overall average is (18 + 12 + 17 + 13 + 9) / 5 = 13.8, so `x` joins group 1, without a role.

### Step 4 – Balancing the groups

The serpentine alone balances well only when there are many rounds. With few roles, or a few very
high or very low averages, the best and the worst group can end up several points apart (with the
development seed, before this step: 4 to 6 points in most units).

The measurements in this section were made with the development seed (`DataSeeder`), which was later
replaced by the demonstration database dump (issue #121), so the same units in the dump may give
slightly different numbers.

So, at the end, two students **of the same role** in different groups are swapped whenever the swap
improves the balance; the students left over, who have no role, can only be swapped with each other.
This repeats until no swap improves it. A swap improves the balance if it lowers the difference
between the best and the worst group average or, with the same difference, brings the group
averages closer to the average of all the students.

Nobody changes role, so the preferences from step 1 are kept, and the group sizes do not change.
Groups and students are always tried in the same order, so the result is still deterministic.

Example with roles `A, B, C` and 2 groups. The serpentine gives:

| | A | B | C | Average |
|---|---|---|---|---|
| Group 1 | 20.0 | 14.0 | 13.0 | 15.67 |
| Group 2 | 10.0 | 15.0 | 0.0 | 8.33 |

7.33 apart. Swapping the two A students gives group 1 = (10 + 14 + 13) / 3 = 12.33 and group 2 =
(20 + 15 + 0) / 3 = 11.67, only 0.67 apart. No other swap improves it, so this is the result.

With the development seed, the difference between the best and the worst group was then about 1 point
or less in every unit except PW (3.36), whose groups had only 2 members and included students with
extreme averages and students without one.

### How good the balance is

The seed had awkward cases on purpose, so the algorithm was also checked on generated units. The two
checks below are tests in `RoleDistributionAlgorithmTest`, so they run on every build:

| Check | Result when measured |
|---|---|
| 200 small units (2 or 3 groups, averages 8 to 19) compared with the **best possible** distribution, found by trying every placement that keeps the roles | best possible in 135 of 200; on average 0.10 points worse; 1.36 in the worst unit |
| 60 units of 30 to 150 students with real-like averages (mostly 11 to 15) | best and worst group 0.15 points apart on average, 0.58 at most |

Before step 4, with the serpentine alone, small units reached the best possible in only about 1 in 4
cases, and could be more than 6 points from it.

Speed (measured on a development laptop): about 3 ms for 120 students and up to about 180 ms for 500
(groups of 3 are the slowest; groups of 5 or 6 take under 80 ms). The time grows roughly with the cube of
the number of students, so units much larger than 500 would need a faster step 4.

Repeating step 4 from several shuffled starting points was also tried. It reaches the best possible
more often in small units (96% of the cases), but in units of 20 to 60 students it only lowered the
average difference from 0.51 to 0.39 points and makes every request about 11 times slower, so it was
left out.

### Known limitations

- The grade average used is the student's global average (`Student.gradeAverage`).
- Step 4 stops when no single swap helps. That is often, but not always, the best possible balance
  with the same roles (see "How good the balance is"). No fixed limit (e.g. "at most 2 points
  apart") can be promised, because small groups with extreme averages may not allow it.
- Placing the students left over is greedy (one at a time), so it is not always the best possible
  combination when several are left over.
- A student left over has no role in their group.

## Saving the groups (issue #55)

`GET /role-distribution` calculates the groups on every request, so they change whenever the
preferences, grades or enrollments change. When the teacher is happy with them, they save them as the
final result:

| Endpoint | Who | What it does |
|---|---|---|
| `POST /api/assignments/{idAssignment}/groups` | teacher | runs the distribution with the current data and saves its groups (201); 409 if they were already saved |
| `GET /api/assignments/{idAssignment}/groups` | teacher, administrator | the saved groups with the members, their roles and averages; `groups` is empty while nothing is saved |
| `DELETE /api/assignments/{idAssignment}/groups` | teacher of the unit, administrator | deletes the saved groups (204), so they can be formed again |
| `GET /api/assignments/{idAssignment}/groups/students/{studentNumber}` | student | the student's group number and colleagues (number and name only); 404 while the groups are not formed, 403 if the student is not in the unit |

They are stored in `unit_groups` (one row per group, with the group average when it was saved) and
`student_groups` (one row per member, with the role, the preference rank and the student's average when
it was saved). A student left over has `role` and `preferenceRank` null; the teacher's page shows
"sem role".

The student endpoint uses its own DTO (`StudentGroupResponse`) that has no `role`, `preferenceRank` or
average fields, so a role can never reach a student by mistake.

Deleting the group configuration also deletes the saved groups, since they were formed with the old
roles. Students enrolled after the groups were saved are in no group (404 for them) until the
administrator deletes the groups and the teacher saves them again.

## Students removed from a unit (issue #83)

Removing a student from a unit (`DELETE /api/units/{idUnit}/students/{studentNumber}`) deletes nothing:
the enrollment (`unit_enrollments.active`) and, if the groups were saved, the student's place
(`student_groups.active`) become inactive. Their grades and average are not touched, and their role
preference is kept but ignored while they are inactive.

An inactive student disappears from the platform: from the unit's student list and count, the
distribution, the notifications and the saved groups (the teacher's page and the colleagues on the
student page). The group average shown is recalculated with the active members only; the average saved
with the group is kept as it was. The student themselves gets 403 on their group page.

Only the administrator sees them, with two endpoints:

| Endpoint | What it does |
|---|---|
| `GET /api/units/{idUnit}/students/inactive` | the student numbers removed from the unit |
| `POST /api/units/{idUnit}/students/{studentNumber}/reactivate` | reactivates the student (200); 409 if already active, 404 if never in the unit |

Associating a removed student again with `POST /students` returns 409: they must be reactivated, so
they get back what they had.

Example: group 1 saved with Ana (16), Carlos (14), Eva (13) and Gonçalo (11), average 13.5.

| Moment | The teacher sees in group 1 | Average |
|---|---|---|
| Groups saved | Ana, Carlos, Eva, Gonçalo | 13.5 |
| Ana removed from the unit | Carlos, Eva, Gonçalo | 12.67 |
| Ana reactivated | Ana, Carlos, Eva, Gonçalo (Ana as Leader again) | 13.5 |

On reactivation:

- Before the groups are saved: the student comes back with their preference and takes part in the
  distribution as before.
- After the groups are saved: the student returns to the same group, with the same place and role.
- If the groups were deleted and formed again while the student was inactive, their old place no
  longer exists: they are in no group, like a student enrolled after the groups were saved.
