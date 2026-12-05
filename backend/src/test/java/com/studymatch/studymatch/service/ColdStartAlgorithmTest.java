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
        // 25 students who all answered the quiz: five of each of the five profiles ("A0".."A4" are analytical, etc.)
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            candidates.addAll(List.of(student("A" + i, ANALYTICAL), student("C" + i, CREATIVE),
                    student("O" + i, ORGANIZER), student("E" + i, EXECUTOR), student("L" + i, LEADER)));
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        // 25 divides evenly by 5: five full groups
        assertEquals(List.of(5, 5, 5, 5, 5), sizes(groups));
        // The ideal case of the issue: every group has the five different profiles, one of each
        groups.forEach(group -> assertEquals(5, distinctProfiles(group)));
        // Nobody is lost or placed twice
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("A common profile is spread over the groups instead of piling up in one")
    void commonProfileIsSpread() {
        // 9 students in groups of 3 (3 groups): analytical is the most common profile (6), then creative (2), leader (1)
        List<Candidate> candidates = students(ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL, ANALYTICAL,
                CREATIVE, CREATIVE, LEADER);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(3, candidates);

        for (List<Placement> group : groups) {
            // The six analytical students are split evenly (2 per group) instead of filling two groups with them
            assertEquals(2, group.stream().filter(p -> p.profile() == ANALYTICAL).count());
            // The third place of each group goes to a different profile (creative, creative, leader)
            assertEquals(2, distinctProfiles(group));
        }
    }

    @Test
    @DisplayName("Students without quiz fill the places left, and the others are spread over the groups")
    void studentsWithoutQuizFillTheRest() {
        // 10 students in groups of 5: four answered the quiz (four different profiles) and six did not ("91".."96")
        List<Candidate> candidates = new ArrayList<>(students(ANALYTICAL, CREATIVE, ORGANIZER, LEADER));
        for (int i = 1; i <= 6; i++) {
            candidates.add(student("9" + i)); // no quiz
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        assertEquals(List.of(5, 5), sizes(groups));
        for (List<Placement> group : groups) {
            // The students with a profile are split between the groups (2 and 2), not all in group 1
            assertEquals(2, group.stream().filter(p -> p.profile() != null).count());
            // The students without quiz have no profile and fill the 3 places left in each group
            assertEquals(3, group.stream().filter(p -> p.profile() == null).count());
        }
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Nobody answered the quiz: the groups are still formed, with the right sizes")
    void nobodyAnswered() {
        // 7 students, none answered the quiz
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            candidates.add(student("00" + i));
        }

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(3, candidates);

        // 7 in groups of 3: 2 full groups and 1 left over, who joins group 1 (rule of issue #24)
        assertEquals(List.of(4, 3), sizes(groups));
        // Without quiz nobody gets a profile
        assertTrue(groups.stream().flatMap(List::stream).allMatch(p -> p.profile() == null));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("With a tie, the profile that counts is the one the group needs most")
    void tieCountsTheMissingProfile() {
        // 4 students in groups of 2 (2 groups): two leaders, one analytical and "003", whose quiz tied between
        // leader and creative. The two leaders go to different groups and the analytical joins one of them, so
        // "003" joins the other leader
        List<Candidate> candidates = List.of(student("001", LEADER), student("002", ANALYTICAL),
                student("003", LEADER, CREATIVE), student("004", LEADER));

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(2, candidates);

        Placement tie = groups.stream().flatMap(List::stream)
                .filter(p -> p.candidate().studentNumber().equals("003")).findFirst().orElseThrow();
        // Their group already has a leader, so the profile that counts for "003" is the missing one: creative
        assertEquals(CREATIVE, tie.profile());
        // Each group ends up with exactly one leader: the leaders without a tie were split
        groups.forEach(group -> assertEquals(1, group.stream().filter(p -> p.profile() == LEADER).count()));
    }

    @Test
    @DisplayName("Not divisible, few left over: they join existing groups (11 in groups of 5 -> 6 and 5)")
    void leftoversJoinGroups() {
        // 11 students in groups of 5: two of each profile, plus one more analytical
        List<Candidate> candidates = students(ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER,
                ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER, ANALYTICAL);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        // 2 full groups and 1 left over (1 <= 2 groups), who joins group 1: sizes 6 and 5 (issue #24)
        assertEquals(List.of(6, 5), sizes(groups));
        // Both groups still have the five profiles (group 1 has the extra analytical)
        groups.forEach(group -> assertEquals(5, distinctProfiles(group)));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Not divisible, many left over: one more, smaller group (13 in groups of 5 -> 5, 4 and 4)")
    void oneMoreGroup() {
        // 13 students in groups of 5: three analytical, creative and organizers; two executors and leaders
        List<Candidate> candidates = students(ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER,
                ANALYTICAL, CREATIVE, ORGANIZER, EXECUTOR, LEADER, ANALYTICAL, CREATIVE, ORGANIZER);

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        // 2 full groups and 3 left over (3 > 2 groups): one more group, and sizes differ by at most one
        assertEquals(List.of(5, 4, 4), sizes(groups));
        // Same number of groups as the role distribution (issue #24)
        assertEquals(RoleDistributionAlgorithm.numberOfGroups(13, 5), groups.size());
        // No profile repeats inside a group: every member of each group has a different profile
        groups.forEach(group -> assertEquals(group.size(), distinctProfiles(group)));
        assertEveryStudentOnce(candidates, groups);
    }

    @Test
    @DisplayName("Fewer students than one group: a single group with all of them")
    void fewerThanOneGroup() {
        // 3 students but groups of 4 (e.g. students removed after the configuration was made)
        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(4, students(LEADER, CREATIVE, LEADER));

        // A single, smaller group instead of failing or leaving students out
        assertEquals(List.of(3), sizes(groups));
    }

    @Test
    @DisplayName("No students: no groups")
    void noStudents() {
        // The service refuses a unit without students before calling the algorithm; here the algorithm alone
        // must just return no groups instead of failing
        assertEquals(List.of(), ColdStartAlgorithm.formGroups(4, List.of()));
    }

    @Test
    @DisplayName("The result is deterministic and does not depend on the order the students arrive in")
    void deterministic() {
        // The same 7 students, once in order and once reversed
        List<Candidate> candidates = students(LEADER, ANALYTICAL, LEADER, CREATIVE, EXECUTOR, LEADER, ORGANIZER);
        List<Candidate> reversed = new ArrayList<>(candidates);
        Collections.reverse(reversed);

        // Running twice with the same data gives the same groups (so the preview matches what is saved)
        assertEquals(ColdStartAlgorithm.formGroups(3, candidates), ColdStartAlgorithm.formGroups(3, candidates));
        // The order the database returns the students in does not change the groups either
        assertEquals(ColdStartAlgorithm.formGroups(3, candidates), ColdStartAlgorithm.formGroups(3, reversed));
    }

    @Test
    @DisplayName("The example of docs/cold-start-groups.md gives the groups shown there")
    void documentedExample() {
        // The example of the documentation: 10 students in groups of 5 - three analytical, two creative,
        // two organizers, one leader and two without quiz ("091" and "092")
        List<Candidate> candidates = new ArrayList<>(students(ANALYTICAL, ANALYTICAL, ANALYTICAL, CREATIVE, CREATIVE,
                ORGANIZER, ORGANIZER, LEADER));
        candidates.add(student("091"));
        candidates.add(student("092"));

        List<List<Placement>> groups = ColdStartAlgorithm.formGroups(5, candidates);

        // The profiles of each group (sorted, null = no quiz) are exactly the two columns of the table in the doc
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
        // 52 students in 10 groups: 2 left over, so the first 2 groups have 6 and the others 5
        assertArrayEquals(new int[]{6, 6, 5, 5, 5, 5, 5, 5, 5, 5}, ColdStartAlgorithm.capacities(52, 10));
        // 8 students in 2 groups divide evenly: no group gets an extra member
        assertArrayEquals(new int[]{4, 4}, ColdStartAlgorithm.capacities(8, 2));
    }

    @Test
    @DisplayName("A group size of zero is refused")
    void invalidGroupSize() {
        // Groups of 0 make no sense (the configuration only allows 2 to 10): the algorithm refuses them
        assertThrows(IllegalArgumentException.class, () -> ColdStartAlgorithm.formGroups(0, students(LEADER)));
    }
}
