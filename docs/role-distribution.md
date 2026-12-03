## Role Distribution (issues #23 and #24)

Splits the students of a curricular unit by the roles of its group configuration, using the
preferences they submitted, and then deals them into groups with similar grade averages.
When the number of students is not a multiple of the group size, the students left over join
existing groups (issue #24).

Code: `RoleDistributionAlgorithm` (the algorithm, no database) and `RoleDistributionService`
(loads the data and calls it).

This algorithm is meant for units where **every student already has a grade average**. In the first
semester nobody has grades yet, and a different algorithm is used.

**For safety reasons:** a student without an average (or without a `Student` record) is not expected. If it
happens anyway, the algorithm still works instead of failing: that student loses disputed roles to
students with an average, is among the first to be left over (step 0, after the students without
preferences), goes last when their role is dealt into the groups, is left out of their
group's average, and appears in the response with `gradeAverage` (and possibly `nameStudent`) as `null`.
This exists only to guarantee the distribution never breaks; it is not a supported scenario.

### Endpoint

```
GET /api/units/{idUnit}/role-distribution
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

### Known limitations

- The grade average used is the student's global average (`Student.gradeAverage`).
- The serpentine balances the averages well but not perfectly (e.g. with an odd number of rounds
  a group can be slightly favoured).
- Placing the students left over is greedy (one at a time), so it is not always the best possible
  combination when several are left over.
- A student left over has no role in their group.
