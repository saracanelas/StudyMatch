package com.studymatch.studymatch.service;

import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Assignment;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Candidate;
import com.studymatch.studymatch.service.RoleDistributionAlgorithm.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests of {@link RoleDistributionAlgorithm}.
 */
class RoleDistributionAlgorithmTest {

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
     * Students left over have no role, so they are not in it.
     */
    private static Map<String, String> roleOf(Result result) {
        return result.studentsByRole().values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(a -> a.candidate().studentNumber(), Assignment::role));
    }

    /**
     * The average of a group, leaving out (not expected) members without an average; null if none has one.
     */
    private static Double average(List<Assignment> group) {
        List<Double> averages = group.stream().map(a -> a.candidate().gradeAverage())
                .filter(java.util.Objects::nonNull).toList();
        return averages.isEmpty() ? null : averages.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }

    /**
     * The difference between the best and the worst group average.
     */
    private static double spread(List<List<Assignment>> groups) {
        List<Double> averages = groups.stream().map(RoleDistributionAlgorithmTest::average)
                .filter(java.util.Objects::nonNull).toList();
        return averages.isEmpty() ? 0
                : Collections.max(averages) - Collections.min(averages);
    }

    /**
     * The student numbers of a list of assignments, in order (e.g. the members of a group).
     */
    private static List<String> numbers(List<Assignment> assignments) {
        return assignments.stream().map(a -> a.candidate().studentNumber()).toList();
    }

    // ----- Number of groups and invalid input -----

    @Test
    @DisplayName("numberOfGroups rounds down, unless more students are left over than there are groups")
    void numberOfGroups() {
        assertEquals(2, RoleDistributionAlgorithm.numberOfGroups(8, 4));   // exact: 2 groups of 4
        assertEquals(2, RoleDistributionAlgorithm.numberOfGroups(10, 4));  // 2 left over, 2 groups: 5 and 5
        assertEquals(10, RoleDistributionAlgorithm.numberOfGroups(52, 5)); // 2 left over, 10 groups: 2 of 6, 8 of 5
        assertEquals(3, RoleDistributionAlgorithm.numberOfGroups(13, 5));  // 3 left over, only 2 groups: one more group
        assertEquals(1, RoleDistributionAlgorithm.numberOfGroups(3, 4));   // fewer students than one group
        assertEquals(0, RoleDistributionAlgorithm.numberOfGroups(0, 4));   // no students, no groups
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

    // ----- Step 3: students left over (issue #24) -----

    @Test
    @DisplayName("students left over join different groups instead of leaving places empty")
    void leftoversJoinDifferentGroups() {
        // 10 students in groups of 4: 2 full groups and 2 students left over, one for each group
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            candidates.add(student("s" + i, 10.0 + i, "Leader", "Developer", "Tester"));
        }
        Result result = RoleDistributionAlgorithm.distribute(
                List.of("Leader", "Developer", "Developer", "Tester"), candidates);

        assertEquals(2, result.numberOfGroups());
        assertEquals(List.of(5, 5), result.groups().stream().map(List::size).toList());
    }

    @Test
    @DisplayName("the student left over joins the group whose average gets closest to the overall one")
    void leftoverPlacement() {
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("a1", 18.0, "A", "B"), student("a2", 12.0, "A", "B"),
                student("b1", 17.0, "B", "A"), student("b2", 13.0, "B", "A"),
                student("x", 9.0, "B", "A")));

        assertEquals(List.of("a1", "b2", "x"), numbers(result.groups().get(0)));
        assertEquals(List.of("a2", "b1"), numbers(result.groups().get(1)));
        // "x" has no role and is not in the list of any role
        Assignment x = result.groups().get(0).get(2);
        assertNull(x.role());
        assertNull(x.preferenceRank());
        assertFalse(roleOf(result).containsKey("x"));
    }

    @Test
    @DisplayName("students without preferences are left over first, even with the best average, and every role stays within capacity")
    void leftoverWithoutPreferencesFirst() {
        // 5 students in groups of 2: 1 left over. "n" did not answer, so "n" is left over,
        // who has the lowest average and keeps their first choice
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                withoutPreferences("n", 19.0),
                student("1", 15.0, "A", "B"), student("2", 14.0, "B", "A"),
                student("3", 13.0, "A", "B"), student("low", 8.0, "B", "A")));

        assertEquals(Map.of("1", "A", "3", "A", "2", "B", "low", "B"), roleOf(result)); // 2 places each, "n" has none
        assertEquals(List.of(2, 3), result.groups().stream().map(List::size).sorted().toList());
        assertTrue(result.groups().stream().flatMap(List::stream)
                .anyMatch(a -> a.candidate().studentNumber().equals("n") && a.role() == null));
    }

    @Test
    @DisplayName("a student left over does not take part in the roles, so they never take a role from a higher average")
    void leftoverDoesNotCompeteForRoles() {
        // 7 students in groups of 3: 2 groups and 1 left over, the lowest average student, who also wants Leader.
        // The 2 Leader places go to "1" and "2"; "3" (15.0) gets Developer and the left over student gets no role at all
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Developer", "Developer"), List.of(
                student("1", 18.0, "Leader", "Developer"), student("2", 16.0, "Leader", "Developer"),
                student("3", 15.0, "Leader", "Developer"), student("4", 14.0, "Developer", "Leader"),
                student("5", 13.0, "Developer", "Leader"), student("6", 12.0, "Developer", "Leader"),
                student("low", 8.0, "Leader", "Developer")));

        assertEquals(List.of("1", "2"), numbers(result.studentsByRole().get("Leader")));
        assertEquals("Developer", roleOf(result).get("3"));
        assertFalse(roleOf(result).containsKey("low"));
        assertEquals(List.of(3, 4), result.groups().stream().map(List::size).sorted().toList());
    }

    @Test
    @DisplayName("when more students are left over than there are groups, one more group is formed")
    void extraGroup() {
        // 13 students in groups of 5: 2 full groups would leave 3 students over, more than the 2 groups.
        // So there are 3 groups, the serpentine deals everyone, and no group is over the configured size
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            candidates.add(student("s" + i, 10.0 + i, "A", "B", "C", "D", "E"));
        }
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B", "C", "D", "E"), candidates);

        assertEquals(3, result.numberOfGroups());
        assertEquals(List.of(4, 4, 5), result.groups().stream().map(List::size).sorted().toList());
    }

    @Test
    @DisplayName("fewer students than one group form a single smaller group")
    void fewerStudentsThanOneGroup() {
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B", "C", "D"), List.of(
                student("1", 15.0, "A", "B", "C", "D"), student("2", 14.0, "A", "B", "C", "D"),
                student("3", 13.0, "A", "B", "C", "D")));

        assertEquals(1, result.numberOfGroups());
        assertEquals(List.of("1", "2", "3"), numbers(result.groups().get(0)));
        assertEquals(Map.of("1", "A", "2", "B", "3", "C"), roleOf(result));
    }

    @Test
    @DisplayName("no students: no groups and empty roles")
    void noStudents() {
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of());

        assertEquals(0, result.numberOfGroups());
        assertTrue(result.groups().isEmpty());
        result.studentsByRole().values().forEach(list -> assertTrue(list.isEmpty()));
    }

    // ----- Step 4: balance -----

    @Test
    @DisplayName("the balance step swaps students of the same role when the serpentine leaves the groups far apart")
    void balanceSwapsSameRole() {
        // 6 students in groups of 3, one per role in each group. The serpentine alone gives
        // group 1 = a1 (20) + b2 (14) + c1 (13) = 15.67 and group 2 = a2 (10) + b1 (15) + c2 (0) = 8.33: 7.33 apart.
        // Swapping the two A students gives 12.33 and 11.67: only 0.67 apart, and nobody changes role
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B", "C"), List.of(
                student("a1", 20.0, "A", "B", "C"), student("a2", 10.0, "A", "B", "C"),
                student("b1", 15.0, "B", "A", "C"), student("b2", 14.0, "B", "A", "C"),
                student("c1", 13.0, "C", "A", "B"), student("c2", 0.0, "C", "A", "B")));

        assertEquals(List.of("a2", "b2", "c1"), numbers(result.groups().get(0)));
        assertEquals(List.of("a1", "b1", "c2"), numbers(result.groups().get(1)));
        assertEquals(0.67, spread(result.groups()), 0.01);
        assertEquals(Map.of("a1", "A", "a2", "A", "b1", "B", "b2", "B", "c1", "C", "c2", "C"), roleOf(result));
    }

    @Test
    @DisplayName("the balance step changes nothing when no swap of the same role helps")
    void balanceKeepsBalancedGroups() {
        // The serpentine already gives 14.5 in every group, so the groups stay as they were dealt
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("a1", 18.0, "A", "B"), student("a2", 15.0, "A", "B"), student("a3", 12.0, "A", "B"),
                student("b1", 17.0, "B", "A"), student("b2", 14.0, "B", "A"), student("b3", 11.0, "B", "A")));

        assertEquals(0.0, spread(result.groups()), 1e-9);
        assertEquals(List.of("a1", "b3"), numbers(result.groups().get(0)));
    }

    // ----- Quality of the balance -----

    /**
     * The smallest difference between the best and the worst group average that is possible keeping every
     * student's role and the roles of each group: tries every way of placing the students of each role in
     * the places of that role (brute force, so only for small units). Students left over count as one more
     * "role", because they can only take each other's places.
     */
    private static double bestPossibleSpread(List<List<Assignment>> groups) {
        // For each role: the group of each of its places, and its students
        Map<String, List<Integer>> places = new LinkedHashMap<>();
        Map<String, List<Assignment>> students = new LinkedHashMap<>();
        for (int g = 0; g < groups.size(); g++) {
            for (Assignment member : groups.get(g)) {
                String role = String.valueOf(member.role());
                places.computeIfAbsent(role, r -> new ArrayList<>()).add(g);
                students.computeIfAbsent(role, r -> new ArrayList<>()).add(member);
            }
        }
        List<List<Assignment>> current = new ArrayList<>();
        groups.forEach(group -> current.add(new ArrayList<>()));
        return tryEveryPlacement(new ArrayList<>(places.keySet()), 0, places, students, current);
    }

    /**
     * Places the students of the role in every possible order, then the next roles, and
     * returns the smallest difference found.
     */
    private static double tryEveryPlacement(List<String> roles, int index, Map<String, List<Integer>> places,
                                            Map<String, List<Assignment>> students, List<List<Assignment>> current) {
        if (index == roles.size()) {
            return spread(current);
        }
        double best = Double.MAX_VALUE;
        List<Integer> roleGroups = places.get(roles.get(index));
        for (List<Assignment> order : permutations(students.get(roles.get(index)))) {
            for (int i = 0; i < order.size(); i++) {
                current.get(roleGroups.get(i)).add(order.get(i));
            }
            best = Math.min(best, tryEveryPlacement(roles, index + 1, places, students, current));
            for (int i = 0; i < order.size(); i++) {
                List<Assignment> group = current.get(roleGroups.get(i));
                group.remove(group.size() - 1);
            }
        }
        return best;
    }

    /**
     * Every order of the given students.
     */
    private static List<List<Assignment>> permutations(List<Assignment> students) {
        if (students.isEmpty()) {
            return List.of(List.of());
        }
        List<List<Assignment>> result = new ArrayList<>();
        for (int i = 0; i < students.size(); i++) {
            List<Assignment> rest = new ArrayList<>(students);
            Assignment first = rest.remove(i);
            for (List<Assignment> order : permutations(rest)) {
                List<Assignment> withFirst = new ArrayList<>();
                withFirst.add(first);
                withFirst.addAll(order);
                result.add(withFirst);
            }
        }
        return result;
    }

    /**
     * How many placements {@link #bestPossibleSpread} has to try: the product of n! over the roles.
     */
    private static long placementsToTry(List<List<Assignment>> groups) {
        Map<String, Integer> perRole = new LinkedHashMap<>();
        groups.forEach(group -> group.forEach(a -> perRole.merge(String.valueOf(a.role()), 1, Integer::sum)));
        long total = 1;
        for (int count : perRole.values()) {
            for (int i = 2; i <= count; i++) {
                total *= i;
            }
        }
        return total;
    }

    /**
     * A student with a realistic grade average and, 4 times in 5, a random ranking of the roles.
     */
    private static Candidate randomStudent(Random random, int index, List<String> distinctRoles, double average) {
        if (random.nextInt(5) == 0) {
            return withoutPreferences("r" + index, average);
        }
        List<String> ranking = new ArrayList<>(distinctRoles);
        Collections.shuffle(ranking, random);
        return new Candidate("r" + index, average, ranking);
    }

    @Test
    @DisplayName("small units: the groups are usually the most balanced possible, and never far from it")
    void smallUnitsCloseToBestPossible() {
        // Fixed seed: the same 200 units on every run. Each has 2 or 3 groups (with or without students left
        // over) and averages from 8 to 19. The result is compared with the best possible distribution, found by
        // trying every way of placing the students in the groups without changing their roles
        Random random = new Random(24);
        List<List<String>> configurations = List.of(
                List.of("A", "B"), List.of("A", "B", "C"), List.of("A", "A", "B"), List.of("A", "B", "C", "D"));
        int units = 0;
        int best = 0;
        double totalGap = 0;
        double worstGap = 0;
        while (units < 200) {
            List<String> roles = configurations.get(random.nextInt(configurations.size()));
            List<String> distinct = roles.stream().distinct().toList();
            int numberOfStudents = roles.size() * 2 + random.nextInt(roles.size() * 2);
            List<Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < numberOfStudents; i++) {
                candidates.add(randomStudent(random, i, distinct, Math.round((8 + random.nextDouble() * 11) * 100) / 100.0));
            }
            List<List<Assignment>> groups = RoleDistributionAlgorithm.distribute(roles, candidates).groups();
            if (placementsToTry(groups) > 50_000) {
                continue; // too many to try them all in a unit test
            }
            units++;
            double gap = spread(groups) - bestPossibleSpread(groups);
            if (gap < 1e-9) {
                best++;
            }
            totalGap += gap;
            worstGap = Math.max(worstGap, gap);
        }

        assertTrue(best >= units * 6 / 10, "best possible in only " + best + " of " + units + " units");
        assertTrue(totalGap / units <= 0.15, "on average " + totalGap / units + " points worse than the best possible");
        assertTrue(worstGap <= 1.5, "one unit is " + worstGap + " points worse than the best possible");
    }

    @Test
    @DisplayName("real-like units: the best and the worst group end up less than 1 point apart")
    void realLikeUnitsWellBalanced() {
        // Fixed seed: the same 60 units on every run, of 30 to 150 students, with averages like those of
        // students who already passed units (mostly 11 to 15) and one role that most students want first
        Random random = new Random(55);
        List<List<String>> configurations = List.of(
                List.of("A", "B", "C"), List.of("Leader", "Developer", "Developer", "Tester"),
                List.of("A", "B", "C", "D", "E"), List.of("A", "B", "C", "D", "E", "F"));
        double total = 0;
        double worst = 0;
        int units = 60;
        for (int unit = 0; unit < units; unit++) {
            List<String> roles = configurations.get(random.nextInt(configurations.size()));
            List<String> distinct = roles.stream().distinct().toList();
            int numberOfStudents = 30 + random.nextInt(121);
            List<Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < numberOfStudents; i++) {
                double average = Math.round(Math.clamp(13 + random.nextGaussian() * 2, 10, 19.5) * 100) / 100.0;
                Candidate student = randomStudent(random, i, distinct, average);
                if (student.hasPreferences() && random.nextInt(3) > 0) { // the popular role first
                    List<String> ranking = new ArrayList<>(student.rankedRoles());
                    ranking.remove(distinct.get(0));
                    ranking.add(0, distinct.get(0));
                    student = new Candidate(student.studentNumber(), average, ranking);
                }
                candidates.add(student);
            }
            double spread = spread(RoleDistributionAlgorithm.distribute(roles, candidates).groups());
            total += spread;
            worst = Math.max(worst, spread);
        }
        // Measured when this test was written: 0.15 points apart on average and 0.58 in the worst unit
        assertTrue(total / units <= 0.3, "on average " + total / units + " points apart");
        assertTrue(worst < 1, "one unit has groups " + worst + " points apart");
    }

    // ----- Issue #26: edge cases, the 2-value limit between group averages and termination -----

    @Test
    @DisplayName("a single group gets every student, and a disputed role goes to the higher average")
    void singleGroup() {
        // Edge case of the smallest unit: 4 students in groups of 4 form exactly one group, with no one left
        // over. All four want Leader first, so the disputes of step 1 are decided by the average alone
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Developer", "Developer", "Tester"),
                List.of(student("1", 16.0, "Leader", "Developer", "Tester"),
                        student("2", 15.0, "Leader", "Developer", "Tester"),
                        student("3", 14.0, "Leader", "Tester", "Developer"),
                        student("4", 13.0, "Leader", "Tester", "Developer")));

        assertEquals(1, result.numberOfGroups());
        assertEquals(4, result.groups().get(0).size());
        // Round 1: only "1" (highest average) gets Leader, the only place of that role.
        // Round 2: "2" gets a Developer place and "3" the only Tester place, which "4" loses to "3".
        // Round 3: "4" gets the second Developer place, so a lower average ends up in a lower choice
        assertEquals(Map.of("1", "Leader", "2", "Developer", "3", "Tester", "4", "Developer"), roleOf(result));
    }

    @Test
    @DisplayName("groups of 3 to 5 members: in 300 sampled units the group averages differ by less than 2 values")
    void groupAveragesWithinTwoValuesInSampledUnits() {
        // Checks the target of the algorithm: the best and the worst group average less than 2 values apart.
        // This is evidence, not a proof: the fixed seed makes the 300 units the same on every run, so a failure
        // can always be reproduced. The units cover the cases that make balancing harder: 10 to 60 students
        // (small units with few groups to swap between), numbers that do not divide by the group size (students
        // left over, or one more group with empty places) and averages anywhere from 10 to 20
        Random random = new Random(26);
        List<List<String>> configurations = List.of(
                List.of("A", "B", "C"),
                List.of("Leader", "Developer", "Developer", "Tester"),
                List.of("A", "B", "C", "D", "E"));
        for (int unit = 0; unit < 300; unit++) {
            List<String> roles = configurations.get(random.nextInt(configurations.size()));
            List<String> distinct = roles.stream().distinct().toList();
            int numberOfStudents = 10 + random.nextInt(51);
            List<Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < numberOfStudents; i++) {
                candidates.add(randomStudent(random, i, distinct, 10 + random.nextInt(101) / 10.0));
            }

            double spread = spread(RoleDistributionAlgorithm.distribute(roles, candidates).groups());

            assertTrue(spread < 2.0, "unit " + unit + " (" + numberOfStudents + " students, groups of "
                    + roles.size() + "): groups " + spread + " points apart");
        }
    }

    @Test
    @DisplayName("groups of 2: one unit where the 2-value limit cannot be met, and the algorithm picks the best option")
    void groupsOfTwoCanExceedTheLimit() {
        // Known limitation, which is why the test above starts at groups of 3: with only 2 members, a group
        // has a single partner to compensate an average far from the others. Each student gets their first
        // choice, so the A students are paired with the B students, and there are only two ways of doing it:
        //   a1 (20) + b1 (12) = 16 and a2 (10) + b2 (10) = 10 -> 6 points apart
        //   a1 (20) + b2 (10) = 15 and a2 (10) + b1 (12) = 11 -> 4 points apart
        // Both are more than 2 values apart, so the limit cannot be met by any algorithm. What is required is
        // that the algorithm does not give up on balancing and picks the better one (4 points), which is also
        // the best possible spread
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("a1", 20.0, "A", "B"), student("a2", 10.0, "A", "B"),
                student("b1", 12.0, "B", "A"), student("b2", 10.0, "B", "A")));

        assertEquals(Map.of("a1", "A", "a2", "A", "b1", "B", "b2", "B"), roleOf(result));
        assertEquals(4.0, bestPossibleSpread(result.groups()), 1e-9);
        assertEquals(4.0, spread(result.groups()), 1e-9);
    }

    @Test
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @DisplayName("the algorithm stops quickly with a large unit where everyone disputes the same roles")
    void stopsWithLargeUnit() {
        // Checks that every step ends, even with a large unit:
        //   - step 1: every student has the same ranking, so in rounds 1 and 2 more students ask for the role
        //     than it has places, and the ones who lose both disputes only get a role in round 3;
        //   - one in ten students has no preferences, so the end of step 1, which gives them the places still
        //     free, also runs with many students;
        //   - step 3: 502 students in groups of 4 make 125 groups with 2 students left over;
        //   - step 4: 125 groups give many pairs of groups to try swaps between.
        // If any step looped forever, @Timeout would fail the test (in a separate thread, so the test fails
        // after 5 s instead of waiting for the loop to end)
        List<String> roles = List.of("Leader", "Developer", "Developer", "Tester");
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 502; i++) {
            double average = 10.0 + i % 11;
            candidates.add(i % 10 == 0
                    ? withoutPreferences("n" + i, average)
                    : student("n" + i, average, "Leader", "Developer", "Tester"));
        }

        Result result = RoleDistributionAlgorithm.distribute(roles, candidates);

        assertEquals(125, result.numberOfGroups());
        assertEquals(502, result.groups().stream().mapToInt(List::size).sum());
    }

    // ----- Issue #26: exceeded roles, invalid input and the steps checked on their own -----

    @Test
    @DisplayName("numberOfGroups refuses a negative group size")
    void numberOfGroupsNegativeSize() {
        assertThrows(IllegalArgumentException.class, () -> RoleDistributionAlgorithm.numberOfGroups(4, -1));
    }

    @Test
    @DisplayName("an exceeded role keeps the highest averages and moves the lowest to their next choices, whatever the input order")
    void exceededRoleMovesLowestAverages() {
        // 6 students in groups of 3 make 2 groups, so each role has 2 places. Everyone wants Leader first and
        // Developer second, so Leader is exceeded by 4 and Developer by 2. The students are given from the
        // lowest to the highest average, to show the order of the list does not decide who is moved
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Developer", "Tester"), List.of(
                student("6", 11.0, "Leader", "Developer", "Tester"),
                student("5", 12.0, "Leader", "Developer", "Tester"),
                student("4", 14.0, "Leader", "Developer", "Tester"),
                student("3", 15.0, "Leader", "Developer", "Tester"),
                student("2", 16.0, "Leader", "Developer", "Tester"),
                student("1", 18.0, "Leader", "Developer", "Tester")));

        // Round 1: the 2 highest averages keep Leader. Round 2: the next 2 get Developer.
        // Round 3: the 2 lowest averages, moved twice, get Tester
        assertEquals(List.of("1", "2"), numbers(result.studentsByRole().get("Leader")));
        assertEquals(List.of("3", "4"), numbers(result.studentsByRole().get("Developer")));
        assertEquals(List.of("5", "6"), numbers(result.studentsByRole().get("Tester")));
        // preferenceRank says how many times each student was moved (1 = never)
        result.studentsByRole().get("Leader").forEach(a -> assertEquals(1, a.preferenceRank()));
        result.studentsByRole().get("Developer").forEach(a -> assertEquals(2, a.preferenceRank()));
        result.studentsByRole().get("Tester").forEach(a -> assertEquals(3, a.preferenceRank()));
    }

    @Test
    @DisplayName("a student who ranked only a role that is already full still gets the role left over")
    void partialRanking() {
        // Should not happen (rankings are validated when submitted). "1" only ranked A and loses it to "2",
        // who has the higher average. In round 2 "1" has no second choice, so they get the only role with room
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("1", 15.0, "A"),
                student("2", 16.0, "A", "B")));

        assertEquals(Map.of("2", "A", "1", "B"), roleOf(result));
        assertNull(result.studentsByRole().get("B").get(0).preferenceRank()); // given, not chosen
    }

    @Test
    @DisplayName("a missing ranking (null) counts as no preferences: that student is left over first")
    void nullRankingIsNoPreferences() {
        // 3 students in groups of 2: 1 group and 1 student left over. "1" has the best average, but a null
        // ranking, so they are the one left over and the others take the roles
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                new Candidate("1", 19.0, null),
                student("2", 14.0, "A", "B"),
                student("3", 13.0, "A", "B")));

        assertEquals(Map.of("2", "A", "3", "B"), roleOf(result));
        assertEquals(1, result.numberOfGroups());
        assertEquals(3, result.groups().get(0).size());
        assertTrue(result.groups().get(0).stream()
                .anyMatch(a -> a.candidate().studentNumber().equals("1") && a.role() == null));
    }

    @Test
    @DisplayName("nobody submitted preferences: the roles are still filled as configured in every group")
    void nobodySubmittedPreferences() {
        // 8 students in groups of Leader, Developer, Developer, Tester make 2 groups: 2 Leaders, 4 Developers
        // and 2 Testers. Every role is given (preferenceRank null) and every group keeps the configured roles
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            candidates.add(withoutPreferences(String.valueOf(i), 10.0 + i));
        }
        Result result = RoleDistributionAlgorithm.distribute(List.of("Leader", "Developer", "Developer", "Tester"),
                candidates);

        assertEquals(2, result.studentsByRole().get("Leader").size());
        assertEquals(4, result.studentsByRole().get("Developer").size());
        assertEquals(2, result.studentsByRole().get("Tester").size());
        result.studentsByRole().values().forEach(list -> list.forEach(a -> assertNull(a.preferenceRank())));
        for (List<Assignment> group : result.groups()) {
            assertEquals(List.of("Developer", "Developer", "Leader", "Tester"),
                    group.stream().map(Assignment::role).sorted().toList());
        }
    }

    @Test
    @DisplayName("safeguard: when nobody has an average, every student is still placed and the groups stay within size")
    void nobodyHasAverage() {
        // Not a supported scenario (the algorithm is used once there are grades): it only checks that the steps
        // that compare averages (leftovers and balance) do not break. 5 students in groups of 2: 2 groups and
        // 1 student left over
        Result result = RoleDistributionAlgorithm.distribute(List.of("A", "B"), List.of(
                student("1", null, "A", "B"), student("2", null, "B", "A"), student("3", null, "A", "B"),
                student("4", null, "B", "A"), student("5", null, "A", "B")));

        assertEquals(2, result.numberOfGroups());
        assertEquals(List.of(2, 3), result.groups().stream().map(List::size).sorted().toList());
        assertEquals(Set.of("1", "2", "3", "4", "5"), result.groups().stream().flatMap(List::stream)
                .map(a -> a.candidate().studentNumber()).collect(Collectors.toSet()));
        assertEquals(1, result.groups().stream().flatMap(List::stream).filter(a -> a.role() == null).count());
    }

    @Test
    @DisplayName("the order in which the students are given does not change the groups")
    void inputOrderDoesNotMatter() {
        // Fixed seed: the same units on every run. Each unit is distributed twice, the second time with the
        // students shuffled, and both results must be equal (the teacher always sees the same groups)
        Random random = new Random(31);
        List<List<String>> configurations = List.of(
                List.of("Leader", "Developer", "Developer", "Tester"), List.of("A", "B", "C"));
        for (int unit = 0; unit < 50; unit++) {
            List<String> roles = configurations.get(random.nextInt(configurations.size()));
            List<String> distinct = roles.stream().distinct().toList();
            int numberOfStudents = 1 + random.nextInt(30);
            List<Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < numberOfStudents; i++) {
                // Repeated averages on purpose, so the ties by student number are also checked
                candidates.add(randomStudent(random, i, distinct, 10 + random.nextInt(6)));
            }
            List<Candidate> shuffled = new ArrayList<>(candidates);
            Collections.shuffle(shuffled, random);

            Result first = RoleDistributionAlgorithm.distribute(roles, candidates);
            Result second = RoleDistributionAlgorithm.distribute(roles, shuffled);

            assertEquals(first.groups().stream().map(RoleDistributionAlgorithmTest::numbers).toList(),
                    second.groups().stream().map(RoleDistributionAlgorithmTest::numbers).toList(), "unit " + unit);
            assertEquals(roleOf(first), roleOf(second), "unit " + unit);
        }
    }

    /**
     * A member with a role, for the tests that call one step of the algorithm directly.
     */
    private static Assignment member(String number, double average, String role) {
        return new Assignment(new Candidate(number, average, List.of()), role, null);
    }

    @Test
    @DisplayName("step 2: an incomplete round goes to the groups with fewest members, so sizes differ by at most one")
    void incompleteRoundGoesToSmallestGroups() {
        // 3 groups. A fills a full round (1 -> 3). B has only 2 students: every group has 1 member, so the
        // first 2 groups are chosen and, being an odd round, dealt 2 -> 1. C has 2 students: group 3 is now the
        // smallest, then group 1 (lower number wins the tie with group 2), dealt 1 -> 3
        Map<String, List<Assignment>> byRole = new LinkedHashMap<>();
        byRole.put("A", List.of(member("a1", 18, "A"), member("a2", 15, "A"), member("a3", 12, "A")));
        byRole.put("B", List.of(member("b1", 17, "B"), member("b2", 14, "B")));
        byRole.put("C", List.of(member("c1", 16, "C"), member("c2", 13, "C")));

        List<List<Assignment>> groups = RoleDistributionAlgorithm.dealIntoGroups(3, byRole);

        assertEquals(List.of("a1", "b2", "c1"), numbers(groups.get(0)));
        assertEquals(List.of("a2", "b1"), numbers(groups.get(1)));
        assertEquals(List.of("a3", "c2"), numbers(groups.get(2)));
    }

    @Test
    @DisplayName("step 4: students of different roles are never swapped, but students left over can swap with each other")
    void balanceOnlySwapsTheSameRole() {
        // Group 1 = 15, 15, 19 (16.33) and group 2 = 15, 13, 11 (13), 3.33 apart. Every member with a role has a
        // different role, so none of them can move. The two students left over (no role) can swap: that gives
        // 13.67 and 15.67, only 2 apart
        List<List<Assignment>> groups = new ArrayList<>();
        groups.add(new ArrayList<>(List.of(member("a", 15, "A"), member("b", 15, "B"), member("x", 19, null))));
        groups.add(new ArrayList<>(List.of(member("c", 15, "C"), member("d", 13, "D"), member("y", 11, null))));

        RoleDistributionAlgorithm.balanceGroups(groups);

        assertEquals(List.of("a", "b", "y"), numbers(groups.get(0)));
        assertEquals(List.of("c", "d", "x"), numbers(groups.get(1)));
        assertEquals(2.0, spread(groups), 1e-9);
    }

    // ----- Rules that must always hold -----

    @Test
    @DisplayName("random inputs: one role per student except those left over, roles within capacity, at most one extra member per group")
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
            // Students left over: 0 when they divide evenly or when one more group was formed
            int leftovers = Math.max(0, numberOfStudents - groups * roles.size());
            assertTrue(leftovers <= groups);

            // every student appears exactly once in the groups, and once in the roles unless left over
            // (Set.add returns false for a repeated student, which fails the assertTrue)
            Set<String> inRoles = new HashSet<>();
            result.studentsByRole().values().forEach(list -> list.forEach(a ->
                    assertTrue(inRoles.add(a.candidate().studentNumber()))));
            Set<String> inGroups = new HashSet<>();
            result.groups().forEach(list -> list.forEach(a -> assertTrue(inGroups.add(a.candidate().studentNumber()))));
            assertEquals(numberOfStudents - leftovers, inRoles.size());
            assertEquals(numberOfStudents, inGroups.size());

            // roles within capacity: (times the role appears in a group) x (number of groups)
            result.studentsByRole().forEach((role, list) ->
                    assertTrue(list.size() <= Collections.frequency(roles, role) * groups));

            // groups: exactly "leftovers" groups have one extra member (without a role), the others are never
            // over size, sizes differ by at most one, and each role at most as often as configured
            int min = result.groups().stream().mapToInt(List::size).min().orElseThrow();
            int max = result.groups().stream().mapToInt(List::size).max().orElseThrow();
            assertTrue(max <= roles.size() + (leftovers > 0 ? 1 : 0));
            assertEquals(leftovers, result.groups().stream().filter(group -> group.size() > roles.size()).count());
            assertTrue(max - min <= 1);
            // balance: no swap of two students of the same role between groups lowers the difference
            // between the best and the worst group average
            double spread = spread(result.groups());
            for (int g1 = 0; g1 < groups; g1++) {
                for (int g2 = g1 + 1; g2 < groups; g2++) {
                    for (int i = 0; i < result.groups().get(g1).size(); i++) {
                        for (int j = 0; j < result.groups().get(g2).size(); j++) {
                            Assignment x = result.groups().get(g1).get(i);
                            Assignment y = result.groups().get(g2).get(j);
                            if (!java.util.Objects.equals(x.role(), y.role())) {
                                continue;
                            }
                            List<List<Assignment>> swapped = new ArrayList<>();
                            result.groups().forEach(group -> swapped.add(new ArrayList<>(group)));
                            swapped.get(g1).set(i, y);
                            swapped.get(g2).set(j, x);
                            assertTrue(spread(swapped) >= spread - 1e-9);
                        }
                    }
                }
            }

            for (List<Assignment> group : result.groups()) {
                assertEquals(group.size() > roles.size() ? 1 : 0, group.stream().filter(a -> a.role() == null).count());
                for (String role : distinct) {
                    long count = group.stream().filter(a -> role.equals(a.role())).count();
                    assertTrue(count <= Collections.frequency(roles, role));
                }
            }
        }
    }
}
