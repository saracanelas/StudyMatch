## Cold Start Group Formation (issue #19)

When the students have no grades yet, the teacher can form the groups of a curricular unit from the
profiles of the **initial quiz** (issue #18) instead of roles. The teacher chooses the cold start mode
when creating the group configuration and sets only the number of students per group (no roles).
The goal is that every group is **as varied as possible in profiles** (in a group of 5, ideally one of each).

Code: `ColdStartAlgorithm` (the algorithm, no database) and `ColdStartDistributionService`
(loads the students and their quiz results and calls it).

The cold start mode is **always available**: the teacher decides when to use it, in any semester. There is no
automatic transition from the quiz to the grades: the quiz profile and the academic profile (issue #17) measure
different things, so it is the teacher who chooses the mode.

### Configuration

```
POST /api/assignments/{idAssignment}/group-configuration
{ "numberOfStudents": 5, "mode": "COLD_START" }
```

`mode` is `ROLES` (default, as before) or `COLD_START`. In cold start mode no roles can be sent (400 if they
are). The configuration is final, like the one with roles. The students of the unit are notified that the groups
will be formed from the initial quiz (instead of being asked to rank roles); role preferences are refused with 409
for a cold start unit, and the role preferences page only lists the units configured by roles
(`GET /api/students/{studentNumber}/assignments?mode=ROLES`); the "my group" page still lists every open unit.

### Profiles

The profiles are the five values of `QuizRole`: `ANALYTICAL`, `CREATIVE`, `ORGANIZER`, `EXECUTOR`, `LEADER`.
A student's profile is their **dominant profile** in the quiz (the one with most answers). With a tie, the student
has every tied profile, and the one that counts is decided when they are placed (see below).
Students who did not answer the quiz have no profile.

### Number of groups and sizes

Same rule as the role distribution (issue #24), see `docs/role-distribution.md`: with
`full = floor(students / groupSize)` and `leftovers = students mod groupSize`, there are `full` groups if
`leftovers ≤ full` (some groups get one extra member) and `full + 1` groups otherwise (some groups have one member
less). Group sizes differ by at most one; the first groups are the bigger ones.

| Students | Group size | Groups |
|----------|-----------|--------|
| 25 | 5 | 5, 5, 5, 5, 5 |
| 11 | 5 | 6, 5 |
| 13 | 5 | 5, 4, 4 |
| 3  | 4 | 3 |

### Steps

1. **Order.** The students who answered the quiz are placed first. Among them, students with a single profile go
   first, starting with the **most common profile** (it is the hardest to spread); then the students with a tie,
   who are more flexible and fill the profiles still missing. Ties by the lower student number.
2. **Place by variety.** Each student goes to the group (with a free place) where their profile is **least present**
   (ideally absent). With a tie in the quiz, the algorithm tries every profile of the student and keeps the one that
   is least present in the group: **the profile that the group needs most counts**. Remaining ties: the group with
   most free places, then the lower group number.
3. **Students without quiz.** They fill the places left, by student number, always in the group with most free
   places. They have no profile.

The algorithm is deterministic: the same students and answers always give the same groups, whatever the order the
students arrive in.

### Example

10 students in groups of 5: 3 analytical, 2 creative, 2 organizers, 1 leader and 2 without quiz.

| Group 1 | Group 2 |
|---------|---------|
| Analytical | Analytical |
| Analytical | Creative |
| Creative | Organizer |
| Organizer | Leader |
| (no quiz) | (no quiz) |

The three analytical students cannot all be in different groups (there are only two groups), so one group gets two.
Every other profile is spread so that each group has as many different profiles as possible.

### Endpoint

```
GET /api/assignments/{idAssignment}/cold-start-distribution
```

Calculated on every request and **not saved** (like `/role-distribution`). For the teacher and the administrator
only, because it shows the profiles: a teacher only for the units they teach.

| Status | When |
|--------|------|
| 200 | Groups returned |
| 400 | The unit has no students |
| 403 | A student, or a teacher who does not teach the unit |
| 404 | The unit does not exist or has no group configuration |
| 409 | The configuration uses roles |

```json
{
  "idUnit": 1,
  "numberOfStudents": 10,
  "groupSize": 5,
  "numberOfGroups": 2,
  "studentsWithoutQuiz": ["2024009", "2024010"],
  "groups": [
    { "groupNumber": 1, "gradeAverage": null, "members": [
        { "studentNumber": "2024001", "nameStudent": "Ana", "gradeAverage": null,
          "role": "ANALYTICAL", "preferenceRank": null } ] }
  ]
}
```

The groups use the same format as the role distribution: `role` holds the profile that counted for the student
(`null` without quiz) and `preferenceRank` is always `null`.

### Saving and consulting

The groups are saved and read exactly like the others (issue #55): `POST /api/assignments/{idAssignment}/groups` forms them
with the mode of the configuration and saves them, and the profile is saved in the `role` of each member.
`GET /api/assignments/{idAssignment}/groups` (teacher / administrator) shows the profiles; the student endpoint
`GET /api/assignments/{idAssignment}/groups/students/{studentNumber}` only returns the number and name of each colleague,
so **profiles, like roles, are never shown to students**.
`/role-distribution` answers 409 for a cold start unit, because it has no roles.
