## Role Distribution (issue #23)

Splits the students of a curricular unit by the roles of its group configuration, using the
preferences they submitted, and then deals them into groups with similar grade averages.

Code: `RoleDistributionAlgorithm` (the algorithm, no database) and `RoleDistributionService`
(loads the data and calls it).

This algorithm is meant for units where **every student already has a grade average**. In the first
semester nobody has grades yet, and a different algorithm is used.

**For safety reasons:** a student without an average (or without a `Student` record) is not expected. If it
happens anyway, the algorithm still works instead of failing: that student loses disputed roles to
students with an average, goes last when their role is dealt into the groups, is left out of their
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
  "numberOfGroups": 3,
  "studentsWithoutPreferences": ["2024007"],
  "roles": [
    { "role": "Leader", "capacity": 3,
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

### Number of groups

`numberOfGroups = ceil(students / groupSize)`. Groups are never bigger than the size chosen by the
teacher; when the students do not divide evenly, some groups have one member fewer
(10 students in groups of 4 → 3 groups of 4, 3 and 3). Those groups are missing one of the roles.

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
3. Students **without preferences** are placed at the end, ordered by student number, each in the
   role with the most free places (ties: the first role in the teacher's order).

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
has a role more times than the configuration says.

### Known limitations

- The grade average used is the student's global average (`Student.gradeAverage`).
- The serpentine balances the averages well but not perfectly (e.g. with an odd number of rounds
  a group can be slightly favoured).
