# Performance Tests with Apache JMeter

> Added after the code delivery of 2026-12-06.

This folder has the JMeter test plan for the StudyMatch API, the results of the
two required experiments (baseline and load) and their analysis.

| File | Contents |
|---|---|
| `StudyMatch.jmx` | Test plan (JMeter 5.6.3), parameterised for both experiments |
| `results/baseline/results.jtl` | Raw results of the baseline test (CSV, one line per request) |
| `results/baseline/report/index.html` | JMeter HTML dashboard of the baseline test |
| `results/load/results.jtl` | Raw results of the load test |
| `results/load/report/index.html` | JMeter HTML dashboard of the load test |

## Selected Operations

The plan tests five read-only endpoints. Because they do not change the database,
the test can be repeated as often as needed against the demonstration data.

| # | Endpoint | Why it was selected |
|---|---|---|
| 1 | `GET /api/students` | Lists every student: the largest response (about 33 KB), opened on every visit to the admin's student management page |
| 2 | `GET /api/students/{id}/profile` | The student profile, calculated from the academic record (best grade per unit). It is what group formation is built on |
| 3 | `GET /api/students/{id}/enrollments` | The academic history of a student (units and grades) |
| 4 | `GET /api/assignments/{id}/groups` | The saved groups of an assignment, with members and roles, which students and teachers consult |
| 5 | `GET /api/assignments/{id}/role-distribution` | Runs the group formation algorithm with the current data, without saving. It is the most expensive operation in the API |

Generating and saving groups (`POST /api/assignments/{id}/groups`) was left out
on purpose: it only works once per assignment (it answers 409 after that), so it
cannot be repeated thousands of times. Endpoint 5 runs the same algorithm without
saving, so it measures the cost of forming the groups.

Test data: student `4` (Diogo Pereira, 6 units in his history) and assignment `6`
(unit 2, 2026/27, groups already formed, groups of 3). Both come from the
demonstration dump (`database/studymatch-dump.sql`).

## Test Plan

- **HTTP Cookie Manager**: each virtual user keeps its own `JSESSIONID`, like a
  separate browser.
- **Login once per user** (Once Only Controller): `POST /api/auth/login` as the
  administrator, with an assertion that the response contains `"role":"ADMIN"`.
  Login happens only on the first iteration, so the GET results are not mixed with
  the cost of BCrypt.
- **The five GET requests**, run in order on each iteration, with no think time
  between them.
- **"Status 200" assertion**: any other status code counts as an error.
- **Summary Report** and **Aggregate Report** listeners, for when the plan is
  opened in the JMeter GUI.

Every value is a JMeter property with a default, so it can be changed with `-J`
without editing the plan:

| Property | Default | Meaning |
|---|---|---|
| `users` | 1 | Number of virtual users (threads) |
| `rampup` | 1 | Seconds to start all users |
| `loops` | 50 | Iterations per user (each iteration = 5 requests) |
| `host` / `port` | localhost / 8080 | Backend address |
| `adminEmail` / `adminPassword` | demo administrator | Credentials of an existing administrator |
| `studentId` / `assignmentId` | 4 / 6 | Ids used in the URLs |

## Running the Tests

1. Load the demonstration dump and start the backend (see the main README).
2. Download [Apache JMeter 5.6.3](https://jmeter.apache.org/download_jmeter.cgi)
   (needs Java 8+) and unzip it.
3. From this folder, run each experiment in non-GUI mode (the GUI is only for
   editing the plan). On macOS/Linux, use `jmeter` instead of `jmeter.bat`.

```powershell
# Warm-up (not reported): lets the JVM compile the hot code before measuring
jmeter.bat -n -t StudyMatch.jmx -Jusers=5 -Jrampup=1 -Jloops=20 -l warmup.jtl

# Baseline: 1 user, 50 iterations
jmeter.bat -n -t StudyMatch.jmx -Jusers=1 -Jrampup=1 -Jloops=50 -l results/baseline/results.jtl -e -o results/baseline/report

# Load: 50 concurrent users, 5 s ramp-up, 100 iterations each
jmeter.bat -n -t StudyMatch.jmx -Jusers=50 -Jrampup=5 -Jloops=100 -l results/load/results.jtl -e -o results/load/report
```

`-e -o` generates the HTML dashboard. The output folder must not exist or must be
empty, so delete the old `results/` before running again.

## Experiments

| | Baseline | Load |
|---|---|---|
| Virtual users | 1 | 50 |
| Ramp-up | 1 s | 5 s |
| Iterations per user | 50 | 100 |
| Requests | 251 (1 login + 250 GET) | 25 050 (50 logins + 25 000 GET) |
| Duration | ~3 s | ~26 s |
| Workflow | login, then the 5 GET requests in a loop | the same |

Environment: Windows 11, 16 logical processors, Java 21. The backend (Spring Boot,
default settings, started with `mvnw spring-boot:run`), MySQL 8.0 and JMeter all
ran on the same machine. The tests ran on 2026-12-18 with the demonstration data.

## Results

Response times are in milliseconds. Throughput is in requests per second. The
"Total" row includes the login requests.

### Baseline (1 user)

| Request | Samples | Average | Median | p95 | Max | Throughput | Errors |
|---|---:|---:|---:|---:|---:|---:|---:|
| 01 GET /api/students | 50 | 5.4 | 5 | 7 | 8 | 19.2/s | 0% |
| 02 GET /api/students/{id}/profile | 50 | 4.9 | 5 | 7 | 8 | 19.2/s | 0% |
| 03 GET /api/students/{id}/enrollments | 50 | 4.7 | 4 | 7 | 8 | 19.2/s | 0% |
| 04 GET /api/assignments/{id}/groups | 50 | 14.0 | 14 | 17 | 17 | 19.2/s | 0% |
| 05 GET /api/assignments/{id}/role-distribution | 50 | 21.7 | 22 | 26 | 28 | 19.1/s | 0% |
| **Total** | **251** | **10.4** | **6** | **24** | **78** | **91.6/s** | **0%** |

### Load (50 concurrent users)

| Request | Samples | Average | Median | p95 | Max | Throughput | Errors |
|---|---:|---:|---:|---:|---:|---:|---:|
| 01 GET /api/students | 5 000 | 36.7 | 40 | 51 | 105 | 196.4/s | 0% |
| 02 GET /api/students/{id}/profile | 5 000 | 36.4 | 39 | 51 | 150 | 196.4/s | 0% |
| 03 GET /api/students/{id}/enrollments | 5 000 | 36.2 | 39 | 51 | 100 | 196.5/s | 0% |
| 04 GET /api/assignments/{id}/groups | 5 000 | 45.6 | 49 | 60 | 200 | 196.4/s | 0% |
| 05 GET /api/assignments/{id}/role-distribution | 5 000 | 54.9 | 58 | 70 | 126 | 196.4/s | 0% |
| **Total** | **25 050** | **42.1** | **45** | **65** | **200** | **978.9/s** | **0%** |

Login (one per user): 78 ms in the baseline. Under load, 84 ms on average and a
p95 of 106 ms.

### Baseline vs Load

| Metric (Total) | Baseline | Load | Change |
|---|---:|---:|---|
| Average | 10.4 ms | 42.1 ms | ×4.0 |
| Median | 6 ms | 45 ms | ×7.5 |
| p95 | 24 ms | 65 ms | ×2.7 |
| Throughput | 91.6 req/s | 978.9 req/s | ×10.7 |
| Error rate | 0% | 0% | none |

## Analysis

**Error rate.** No request failed in either experiment: 0 errors in 25 050 requests
under load, every one answered 200, and every login was accepted. With 50
simultaneous sessions the API stays correct. There are no timeouts, no 500s and no
sessions mixed between users.

**Baseline.** With a single user, the three simple reads (student list, profile and
history) take about 5 ms. The two group endpoints are slower: reading the saved
groups takes 14 ms, and calculating the distribution takes 22 ms, about four times
a simple read. This matches what they do. The distribution reads the configuration,
the students of the unit with their profiles and preferences, and then runs the
algorithm. In the baseline the average (10.4 ms) is above the median (6 ms) because
the total mixes fast and slow endpoints. The single 78 ms maximum is the login
(BCrypt is slow on purpose).

**Throughput.** It went from 92 to 979 requests per second, ×10.7 with 50 times
as many users. Throughput did not grow in proportion to the number of users: from
some point on, the server could not answer faster and the requests started to
wait. Little's law confirms this: 979 req/s × 0.042 s ≈ 41 requests in progress at
any moment, almost all of the 50 users (who have no think time between requests).

**Response times.** The average went from 10 to 42 ms, the median from 6 to 45 ms and
the p95 from 24 to 65 ms. The simple reads suffered most: from about 5 ms to about
36 ms (×7). The distribution went from 22 to 55 ms (×2.5). All endpoints now differ
by the same ~30 ms or so of waiting, which means that most of the time under load is
spent waiting for a free resource, not processing the request. A probable cause is
the database connection pool: Spring Boot uses HikariCP with 10 connections by
default (`application.properties` does not change it), so with 50 users, most
requests wait for a connection. MySQL and JMeter competing with the backend for the
same CPU also adds to the wait.

**Stability.** The p95 (65 ms) stays close to the median (45 ms), and the p99 is
78 ms. The highest maximum (200 ms, one request for the groups) is an isolated
case. Response times do not explode under load: they increase, but evenly and in
a predictable way.

**Conclusion.** For a university platform the load used is high. Fifty users
sending requests nonstop, with no pauses, is much more than a real class
consulting groups. Even so, the API stays below 100 ms in 99% of requests with no
errors. The most expensive operation is the group formation calculation, and it
is the first place to look if the number of students grows a lot.

## Limitations

- JMeter, the backend and MySQL ran on the same computer, so they competed for CPU
  and memory. On separate machines the absolute times would be different. The
  comparison between baseline and load is still valid, because both ran under the
  same conditions.
- There is no think time: each user sends the next request as soon as it gets the
  answer, which is more demanding than real use.
- The demonstration database is small (120 students and about 660 enrollments).
  With much more data, the student list and the group formation would take longer.
- Only read operations were tested. Writes (enrollments, grades, forming groups)
  were not measured.
