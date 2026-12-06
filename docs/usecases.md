# Use Cases

![Use cases](use-cases.png)

The diagram above is the one drawn at the start of the project (in Portuguese, like the interface). The platform
grew from it; the list below is the final set of use cases.

**Every user**

- log in and log out (a deactivated account cannot log in).

**Administrator**

- consult the overview of the platform;
- create and edit courses and curricular units, and associate units with courses;
- create, edit, activate and deactivate teachers, and associate them with units;
- create, edit, activate and deactivate students, and enroll them in units per academic year;
- import students from a CSV file;
- create, edit and delete other administrators.

**Teacher**

- consult the students of their units and enter their grades, by hand or from a CSV file;
- create, rename and archive group assignments;
- configure an assignment: number of students per group and the roles, or the cold start mode;
- form the groups, save them, delete them, and export them to a CSV file.

**Student**

- answer the initial quiz (profile identification);
- rank the roles of an assignment;
- consult "Minhas UCs" (units and grades);
- consult the group they were placed in, for each assignment;
- read their notifications.

Differences from the initial diagram: the groups are exported to CSV instead of PDF, and group assignments, academic
years, grades, the CSV imports, activating accounts, the cold start mode, notifications and the management of
administrators were added during the sprints.
