package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.QuizRole;
import com.studymatch.studymatch.service.ColdStartAlgorithm.Candidate;
import com.studymatch.studymatch.service.ColdStartAlgorithm.Placement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static com.studymatch.studymatch.model.QuizRole.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of {@link ColdStartAlgorithm}: variety of profiles, students without quiz, ties and numbers of
 * students that do not divide by the group size.
 */
class ColdStartAlgorithmTest {

    private static Candidate student(String number, QuizRole... profiles) {
        return new Candidate(number, profiles.length == 0 ? Set.of() : EnumSet.of(profiles[0], profiles));
    }

    /** Students "001", "002"... with the given single profiles, in that order. */
    private static List<Candidate> students(QuizRole... profiles) {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < profiles.length; i++) {
            candidates.add(student(String.format("%03d", i + 1), profiles[i]));
        }
        return candidates;
    }

    private static List<Integer> sizes(List<List<Placement>> groups) {
        return groups.stream().map(List::size).toList();
    }

    /** How many different profiles a group has (students without quiz do not count). */
    private static long distinctProfiles(List<Placement> group) {
        return group.stream().map(Placement::profile).filter(Objects::nonNull).distinct().count();
    }

    private static void assertEveryStudentOnce(List<Candidate> candidates, List<List<Placement>> groups) {
        List<String> placed = groups.stream().flatMap(List::stream).map(p -> p.candidate().studentNumber()).toList();
        assertEquals(candidates.size(), placed.size());
        assertEquals(new HashSet<>(candidates.stream().map(Candidate::studentNumber).toList()), new HashSet<>(placed));
    }

    @Test
    @DisplayName("Five of each profile in groups of 5: every group gets one student of each profile")
    void oneOfEachProfile() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            candidates.addAll(List.of(student("A" + i, ANALYTICAL), student("C" + i, CREATIVE),
                    student("O" + i, ORGANIZER), student("E" + i, EXECUTOR), student("L" + i, LEADER)));
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(List.of(5, 5, 5, 5, 5), sizes(groups));
        groups.forEach(group -> assertEquals(5, distinctProfiles(group)));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("A common profile is spread over the groups instead of piling up in one")
    void commonProfileIsSpread() {
        // 6 analytical, 2 creative, 1 leader in 3 groups of 3
        List<Candidate> candidates = students(ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL,
                CREATIVE, CREATIVE, LEADER);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(3, candidates);

        for (List<Placement> group : groups) {
            assertEquals(2, group.stream().filter(p -> p.profile() == ANALYTICAL).count());
            assertEquals(2, distinctProfiles(group));
        }
    }

    @Test
    @DisplayName("Students without quiz fill the places left, and the others are spread over the groups")
    void studentsWithoutQuizFillTheRest() {
        List<Candidate> candidates = new ArrayList<>(students(ANALYTICAL, CREATIVE, ORGANIZER, LEADER));
        for (int i = 1; i <= 6; i++) {
            candidates.add(student("9" + i)); // no quiz
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(List.of(5, 5), sizes(groups));
        for (List<Placement> group : groups) {
            assertEquals(2, group.stream().filter(p -> p.profile() != null).count());
            assertEquals(3, group.stream().filter(p -> p.profile() == null).count());
        }
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Nobody answered the quiz: the groups are still formed, with the right sizes")
    void nobodyAnswered() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            candidates.add(student("00" + i));
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(3, candidates);

        assertEquals(List.of(4, 3), sizes(groups)); // 7 in groups of 3: the one left over joins group 1
        assertTrue(groups.stream().flatMap(List::stream).allMatch(p -> p.profile() == null));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("With a tie, the profile that counts is the one the group needs most")
    void tieCountsTheMissingProfile() {
        // Groups of 2: the two leaders go to different groups and the analytical joins one of them, so the
        // student with a tie (leader / creative) joins the other leader and counts as CREATIVE
        List<Candidate> candidates = List.of(student("001", LEADER), student("002", ANALYTICAL),
                student("003", LEADER, CREATIVE), student("004", LEADER));

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(2, candidates);

        Placement tie = groups.stream().flatMap(List::stream)
                .filter(p -> p.candidate().studentNumber().equals("003")).findFirst().orElseThrow();
        assertEquals(CREATIVE, tie.profile());
        // Both leaders without a tie end up in different groups
        groups.forEach(group -> assertEquals(1, group.stream().filter(p -> p.profile() == LEADER).count()));
    }

    @Test
    @DisplayName("Not divisible, few left over: they join existing groups (11 in groups of 5 -> 6 and 5)")
    void leftoversJoinGroups() {
        List<Candidate> candidates = students(ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER,
                ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER, ANALYTICAL);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(List.of(6, 5), sizes(groups));
        groups.forEach(group -> assertEquals(5, distinctProfiles(group)));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Not divisible, many left over: one more, smaller group (13 in groups of 5 -> 5, 4 and 4)")
    void oneMoreGroup() {
        List<Candidate> candidates = students(ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER,
                ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER, ANALYTICAL, CREATIVE, ORGANIZER);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(List.of(5, 4, 4), sizes(groups));
        // Same number of groups as the role distribution (issue #24)
        assertEquals(RoleDistributionAlgorithm.numberOfGroups(13, 5), groups.size());
        groups.forEach(group -> assertEquals(group.size(), distinctProfiles(group)));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Fewer students than one group: a single group with all of them")
    void fewerThanOneGroup() {
        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(4, students(LEADER, CREATIVE, LEADER));

        assertEquals(List.of(3), sizes(groups));
    }

    @Test
    @DisplayName("No students: no groups")
    void noStudents() {
        assertEquals(List.of(), ColdStartAlgorithm.formGroups(4, List.of()));
    }

    @Test
    @DisplayName("The result is deterministic and does not depend on the order the students arrive in")
    void deterministic() {
        List<Candidate> candidates = students(LEADER, ANALYTICAL, LEADER, CREATIVE, EXECUTOR, LEADER, ORGANIZER);
        List<Candidate> reversed = new ArrayList<>(candidates);
        Collections.reverse(reversed);

        assertEquals(ColdStartAlgorithm.formGroups(3, candidates), ColdStartAlgorithm.formGroups(3, candidates));
        assertEquals(ColdStartAlgorithm.formGroups(3, candidates), ColdStartAlgorithm.formGroups(3, reversed));
    }

    @Test
    @DisplayName("The example of docs/cold-start-groups.md gives the groups shown there")
    void documentedExample() {
        List<Candidate> candidates = new ArrayList<>(students(ANALYTICAL, ANALYTICAL, ANALYTICAL, CREATIVE, CREATIVE,
                ORGANIZER, ORGANIZER, LEADER));
        candidates.add(student("091"));
        candidates.add(student("092"));

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(Arrays.asList(ANALYTICAL, ANALYTICAL, CREATIVE, ORGANIZER, null),
                groups.get(0).stream().map(Placement::profile).sorted(Comparator.nullsLast(
                        Comparator.naturalOrder())).toList());
        assertEquals(Arrays.asList(ANALYTICAL, CREATIVE, ORGANIZER, LEADER, null),
                groups.get(1).stream().map(Placement::profile).sorted(Comparator.nullsLast(
                        Comparator.naturalOrder())).toList());
    }

    @Test
    @DisplayName("capacities: sizes as equal as possible, the first groups get the extra member")
    void capacities() {
        assertArrayEquals(new int[]{6, 6, 5, 5, 5, 5, 5, 5, 5, 5}, ColdStartAlgorithm.capacities(52, 10));
        assertArrayEquals(new int[]{4, 4}, ColdStartAlgorithm.capacities(8, 2));
    }

    @Test
    @DisplayName("A group size of zero is refused")
    void invalidGroupSize() {
        assertThrows(IllegalArgumentException.class, () -> ColdStartAlgorithm.formGroups(0, students(LEADER)));
    }
}
