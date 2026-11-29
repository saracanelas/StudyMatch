package com.studymatch.studymatch.service;

import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Assignment;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Candidate;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests of {@link RoleDistributionAlgorithm}. The algorithm has no database, so the students are built
 * directly in each test and the result is checked without mocks.
 * <ul>
 *   <li>Step 1 (roles): first choices, disputed roles, students without preferences.</li>
 *   <li>Step 2 (groups): the serpentine and the group sizes.</li>
 *   <li>A final test with random inputs checks the rules that must always hold.</li>
 * </ul>
 */
class RoleDistributionAlgorithmTest {

    // ----- Helpers -----

    /**
     * A student who submitted preferences: the ranking goes from the favourite role to the least wanted.
     */
    private static Candidate student(String number, Double average, String... ranking) {
        return new Candidate(number, average, List.of(ranking));
    }

    /**
     * A student who did not submit preferences (empty ranking).
     */
    private static Candidate withoutPreferences(String number, Double average) {
        return new Candidate(number, average, List.of());
    }

    /**
     * The role each student got, as student number -> role, so a whole result can be checked in one assert.
     */
    private static Map<String, String> roleOf(Result result) {
        return result.studentsByRole().values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(a -> a.candidate().studentNumber(), Assignment::role));
    }

    /**
     * The student numbers of a list of assignments, in order (e.g. the members of a group).
     */
    private static List<String> numbers(List<Assignment> assignments) {
        return assignments.stream().map(a -> a.candidate().studentNumber()).toList();
    }

    // ----- Number of groups and invalid input -----

    @Test
    @DisplayName("numberOfGroups rounds up so no group is bigger than the configured size")
    void numberOfGroups() {
        assertEquals(2, RoleDistributionAlgorithm.numberOfGroups(8, 4));  // exact: 2 groups of 4
        assertEquals(3, RoleDistributionAlgorithm.numberOfGroups(10, 4)); // 2.5 rounded up: 4, 3 and 3
        assertEquals(1, RoleDistributionAlgorithm.numberOfGroups(3, 4));  // fewer students than one group
        assertEquals(0, RoleDistributionAlgorithm.numberOfGroups(0, 4));  // no students, no groups
        // A group size of 0 would divide by zero, so it is refused
        assertThrows(IllegalArgumentException.class, () -> RoleDistributionAlgorithm.numberOfGroups(4, 0));
    }

    @Test
    @DisplayName("distribute refuses a configuration without roles")
    void noRoles() {
        List<Candidate> candidates = List.of(withoutPreferences("1", 10.0));
        assertThrows(IllegalArgumentException.class, () -> RoleDistributionAlgorithm.distribute(List.of(), candidates));
    }

    // ----- Step 1: roles -----

    @Test
    @DisplayName("every student gets the first choice when there is room for everyone")
    void everyoneGetsFirstChoice() {
        // 2 students, 1 group: one place in Leader and one in Tester, and they want different roles
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Tester"), List.of(
                student("1", 15.0, "Leader", "Tester"),
                student("2", 14.0, "Tester", "Leader")));

        assertEquals(Map.of("1", "Leader", "2", "Tester"), roleOf(result));
        // preferenceRank 1 = both got their first choice
        result.studentsByRole().values().forEach(list -> list.forEach(a -> assertEquals(1, a.preferenceRank())));
    }

    @Test
    @DisplayName("when a role is full, the student with the higher average keeps it and the other gets the next choice")
    void higherAverageWins() {
        // Both want Leader, which has only one place. "1" is listed first, to show the order of the list
        // does not matter: the higher average decides
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Tester"), List.of(
                student("1", 14.0, "Leader", "Tester"),
                student("2", 15.0, "Leader", "Tester")));

        assertEquals(Map.of("2", "Leader", "1", "Tester"), roleOf(result));
        // "1" got Tester, which was their second choice
        assertEquals(2, result.studentsByRole().get("Tester").get(0).preferenceRank());
    }

    @Test
    @DisplayName("with the same average, the lower student number wins")
    void tieByStudentNumber() {
        // Same average and same first choice: the tie is broken by the student number
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Tester"), List.of(
                student("2", 15.0, "Leader", "Tester"),
                student("1", 15.0, "Leader", "Tester")));

        assertEquals(Map.of("1", "Leader", "2", "Tester"), roleOf(result));
    }

    @Test
    @DisplayName("a first choice beats a higher average's second choice (rounds by preference)")
    void roundsByPreference() {
        // One place per role. Round 1: "1" gets A, "2" loses A, "3" gets B (their first choice).
        // Round 2: "2" asks for B, already taken by "3". Round 3: "2" gets C.
        // So "3" keeps B even with a lower average than "2", because B was their first choice
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B", "C"), List.of(
                student("1", 12.0, "A", "B", "C"),
                student("2", 11.0, "A", "B", "C"),
                student("3", 9.0, "B", "A", "C"))); // lowest average, but B is their first choice

        assertEquals(Map.of("1", "A", "3", "B", "2", "C"), roleOf(result));
    }

    @Test
    @DisplayName("students without preferences fill the roles with most room left, after everyone else")
    void withoutPreferences() {
        // 1 group: Leader has 1 place, Developer has 2. "2" answered and takes Leader in round 1;
        // "1" and "3" did not answer, so they go last to the role with most room: Developer.
        // "1" has the best average, but that does not matter for students without preferences
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Developer", "Developer"), List.of(
                withoutPreferences("1", 18.0),
                student("2", 12.0, "Leader", "Developer"),
                withoutPreferences("3", 11.0)));

        assertEquals(Map.of("2", "Leader", "1", "Developer", "3", "Developer"), roleOf(result));
        // preferenceRank null = the role was given, not chosen
        assertNull(result.studentsByRole().get("Developer").get(0).preferenceRank());
    }

    @Test
    @DisplayName("students without preferences are spread over the roles, the teacher's order breaking ties")
    void withoutPreferencesSpread() {
        // A and B both have 1 free place: "1" gets A (first in the teacher's order), then only B is left for "2"
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                withoutPreferences("1", 12.0),
                withoutPreferences("2", 12.0)));

        assertEquals(Map.of("1", "A", "2", "B"), roleOf(result));
    }

    @Test
    @DisplayName("a ranking that does not match the roles still ends with exactly one role")
    void unknownRolesInRanking() {
        // Should not happen (rankings are validated when submitted), but if a ranking only has a role that
        // does not exist ("X"), the student still gets the role left over instead of having none
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("1", 10.0, "X"),
                student("2", 10.0, "A", "B")));

        assertEquals(Map.of("2", "A", "1", "B"), roleOf(result));
        assertNull(result.studentsByRole().get("B").get(0).preferenceRank());
    }

    // ----- Step 2: groups (serpentine) -----

    @Test
    @DisplayName("each role is dealt in a serpentine by average, the direction alternating from role to role")
    void serpentineAcrossRoles() {
        // 6 students in groups of 2: 3 groups, 3 students in A and 3 in B
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("a1", 18.0, "A", "B"), student("a2", 15.0, "A", "B"), student("a3", 12.0, "A", "B"),
                student("b1", 17.0, "B", "A"), student("b2", 14.0, "B", "A"), student("b3", 11.0, "B", "A")));

        assertEquals(3, result.numberOfGroups());
        // A goes 1 -> 3, then B goes 3 -> 1, so every group ends with an average of 14.5
        assertEquals(List.of("a1", "b3"), numbers(result.groups().get(0)));
        assertEquals(List.of("a2", "b2"), numbers(result.groups().get(1)));
        assertEquals(List.of("a3", "b1"), numbers(result.groups().get(2)));
    }

    @Test
    @DisplayName("a role repeated in the group is dealt in several rounds 1 -> N, N -> 1")
    void serpentineWithinRole() {
        // Every member is a Dev: 4 students, 2 groups, so Dev is dealt in 2 rounds
        Result result = RoleDistributionAlgorithm.distribute(List.of("Dev", "Dev"), List.of(
                student("1", 20.0, "Dev"), student("2", 15.0, "Dev"),
                student("3", 10.0, "Dev"), student("4", 5.0, "Dev")));

        // Round 1 (1 -> 2): "1" to group 1, "2" to group 2. Round 2 (2 -> 1): "3" to group 2, "4" to group 1
        assertEquals(List.of("1", "4"), numbers(result.groups().get(0)));
        assertEquals(List.of("2", "3"), numbers(result.groups().get(1)));
    }

    @Test
    @DisplayName("each role is ordered by average, ties by student number, before being dealt into the groups")
    void orderWithinRole() {
        // The students are given in the "wrong" order on purpose; "1" and "2" have the same average
        Result result = RoleDistributionAlgorithm.distribute(List.of("A"), List.of(
                student("3", 9.0, "A"), student("2", 10.0, "A"), student("1", 10.0, "A")));

        assertEquals(List.of("1", "2", "3"), numbers(result.studentsByRole().get("A")));
        // 3 groups of 1: the best goes to group 1 and the worst to group 3
        assertEquals(List.of("1"), numbers(result.groups().get(0)));
        assertEquals(List.of("3"), numbers(result.groups().get(2)));
    }

    @Test
    @DisplayName("safeguard: an unexpected student without an average loses a disputed role and goes last in the role")
    void withoutAverageSafeguard() {
        // Not a supported scenario (this algorithm is only used once there are grades): it only checks that a
        // missing average does not break the algorithm. 2 groups, so 2 places in Leader and 2 in Tester.
        // Round 1: "3" and "2" take Leader, "4" takes Tester, "1" loses Leader. Round 2: "1" takes Tester
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Tester"), List.of(
                student("1", null, "Leader", "Tester"),   // no average: loses Leader to "2", even with 9.5
                student("2", 9.5, "Leader", "Tester"),
                student("3", 12.0, "Leader", "Tester"),
                student("4", 11.0, "Tester", "Leader")));

        assertEquals(Map.of("3", "Leader", "2", "Leader", "4", "Tester", "1", "Tester"), roleOf(result));
        assertEquals(List.of("4", "1"), numbers(result.studentsByRole().get("Tester"))); // "1" goes last
    }

    @Test
    @DisplayName("when students do not fill every group, group sizes differ by at most one")
    void unevenGroups() {
        // 10 students in groups of 4: 3 groups and 12 places, so 2 places stay empty.
        // Provisional behaviour, to be replaced by issue #24
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            candidates.add(student("s" + i, 10.0 + i, "Leader", "Developer", "Tester"));
        }
        Result result = RoleDistributionAlgorithm.distribute(
                List.of("Leader", "Developer", "Developer", "Tester"), candidates);

        assertEquals(3, result.numberOfGroups());
        // Sorted so the check does not depend on which group got the extra member
        List<Integer> sizes = result.groups().stream().map(List::size).sorted().toList();
        assertEquals(List.of(3, 3, 4), sizes);
    }

    // ----- Rules that must always hold -----

    @Test
    @DisplayName("random inputs: one role per student, roles within capacity, balanced groups never over size")
    void invariantsOnRandomInputs() {
        // Fixed seed: the "random" inputs are the same on every run, so a failure can be reproduced
        Random random = new Random(23);
        // Configurations with repeated roles, few roles, many roles and only one role
        List<List<String>> configurations = List.of(
                List.of("Leader", "Developer", "Developer", "Tester"),
                List.of("A", "B"),
                List.of("A", "B", "C", "D", "E"),
                List.of("Dev", "Dev", "Dev"));
        for (int run = 0; run < 200; run++) {
            // Build a random unit: a configuration and 1 to 40 students
            List<String> roles = configurations.get(random.nextInt(configurations.size()));
            List<String> distinct = List.copyOf(new java.util.LinkedHashSet<>(roles));
            int numberOfStudents = 1 + random.nextInt(40);
            List<Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < numberOfStudents; i++) {
                // Mostly real averages, with a few unexpected missing ones to check the safeguard
                Double average = random.nextInt(10) == 0 ? null : 10 + random.nextInt(100) / 10.0;
                if (random.nextInt(4) == 0) {
                    // About 1 in 4 students does not answer
                    candidates.add(withoutPreferences("n" + i, average));
                } else {
                    // The others rank every role in a random order (as a valid submission would)
                    List<String> ranking = new ArrayList<>(distinct);
                    Collections.shuffle(ranking, random);
                    candidates.add(new Candidate("n" + i, average, ranking));
                }
            }

            Result result = RoleDistributionAlgorithm.distribute(roles, candidates);
            int groups = result.numberOfGroups();

            // every student appears exactly once, in the roles and in the groups
            // (Set.add returns false for a repeated student, which fails the assertTrue)
            Set<String> inRoles = new HashSet<>();
            result.studentsByRole().values().forEach(list -> list.forEach(a ->
                    assertTrue(inRoles.add(a.candidate().studentNumber()))));
            Set<String> inGroups = new HashSet<>();
            result.groups().forEach(list -> list.forEach(a -> assertTrue(inGroups.add(a.candidate().studentNumber()))));
            assertEquals(numberOfStudents, inRoles.size());
            assertEquals(numberOfStudents, inGroups.size());

            // roles within capacity: (times the role appears in a group) x (number of groups)
            result.studentsByRole().forEach((role, list) ->
                    assertTrue(list.size() <= Collections.frequency(roles, role) * groups));

            // groups: never over size, sizes differ by at most one, each role at most as often as configured
            int min = result.groups().stream().mapToInt(List::size).min().orElseThrow();
            int max = result.groups().stream().mapToInt(List::size).max().orElseThrow();
            assertTrue(max <= roles.size());
            assertTrue(max - min <= 1);
            for (List<Assignment> group : result.groups()) {
                for (String role : distinct) {
                    long count = group.stream().filter(a -> a.role().equals(role)).count();
                    assertTrue(count <= Collections.frequency(roles, role));
                }
            }
        }
    }
}
