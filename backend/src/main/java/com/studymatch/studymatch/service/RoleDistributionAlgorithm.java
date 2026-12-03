package com.studymatch.studymatch.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Algorithm that forms the groups of a unit in three steps:
 * <ol>
 *   <li>gives every student exactly one role, following their preferences ({@link #assignRoles});</li>
 *   <li>distributes the students of each role over the groups in a serpentine by grade average,
 *       so the groups end up with similar averages ({@link #dealIntoGroups});</li>
 *   <li>when the students do not divide evenly by the group size, places the students left over, without a
 *       role, one per group, where they keep the group closest to the overall average ({@link #placeLeftovers}).</li>
 * </ol>
 * It only works on the data it receives (no database), which makes it easy to test.
 * The result is deterministic: the same input always gives the same distribution.
 * The strategy, with examples, is documented in docs/role-distribution.md.
 */
public final class RoleDistributionAlgorithm {

    // Only static methods: the class is never instantiated
    private RoleDistributionAlgorithm() {}

    /**
     * A student of the unit, as the algorithm receives it, i.e. only the data needed to give them
     * a role and place them in a group.
     *
     * @param studentNumber the student number, used to break ties (lower number first)
     * @param gradeAverage  the student's grade average. Every student is expected to have one, because this
     *                      algorithm is only used once there are grades (the first semester uses a different
     *                      algorithm). It may still be null in an exceptional, unexpected case; it is handled
     *                      only so the algorithm keeps working (see {@link #CANDIDATES_BY_AVERAGE})
     * @param rankedRoles   the roles ordered by the student, most to least preferred;
     *                      empty if the student did not submit preferences
     */
    public record Candidate(String studentNumber, Double gradeAverage, List<String> rankedRoles) {

        /**
         * Returns true if the student submitted a ranking of the roles.
         */
        boolean hasPreferences() {
            return rankedRoles != null && !rankedRoles.isEmpty();
        }
    }

    /**
     * A student together with the role the algorithm gave them.
     *
     * @param candidate      the student
     * @param role           the role given to the student; null for a student left over (issue #24), who
     *                       only joins a group to balance the averages
     * @param preferenceRank where that role was in the student's ranking, 1,2,3, etc,
     *                       or null if the role was not chosen from the ranking (the student did not submit
     *                       preferences and got the role with most room left) or the student was left over
     */
    public record Assignment(Candidate candidate, String role, Integer preferenceRank) {}

    /**
     * What the algorithm returns.
     *
     * @param numberOfGroups how many groups were formed
     * @param studentsByRole the students of each role, best average first; the roles keep the teacher's order.
     *                       The students left over (issue #24) have no role, so they are not here
     * @param groups         the members of each group; position 0 is group 1
     */
    public record Result(int numberOfGroups, Map<String, List<Assignment>> studentsByRole,
                         List<List<Assignment>> groups) {}

    /**
     * Order used both to decide who wins a disputed role and to deal each role into the groups:
     * best average first, ties by the lower student number.
     * Safeguard only: a student without an average is not expected here, but if one appears they go after
     * the students with an average instead of breaking the algorithm.
     */
    static final Comparator<Candidate> CANDIDATES_BY_AVERAGE = Comparator
            .comparing(Candidate::gradeAverage, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(Candidate::studentNumber);

    /**
     * The same order as {@link #CANDIDATES_BY_AVERAGE}, for students that already have a role.
     */
    static final Comparator<Assignment> BY_AVERAGE = Comparator.comparing(Assignment::candidate, CANDIDATES_BY_AVERAGE);

    /**
     * Order used to choose the students left over when the students do not divide evenly by the group size:
     * students without preferences first, then the lowest averages; ties by the higher student number
     * (the exact opposite of {@link #CANDIDATES_BY_AVERAGE}).
     */
    static final Comparator<Candidate> LEFTOVERS_FIRST = Comparator
            .comparing(Candidate::hasPreferences) // false (no preferences) comes first
            .thenComparing(CANDIDATES_BY_AVERAGE.reversed());

    /**
     * Number of groups for the given number of students. The division is rounded down, and the students
     * left over join existing groups, one per group (52 students in groups of 5 gives 10 groups: 2 of 6 and
     * 8 of 5). If more students are left over than there are groups, one more group is formed instead, so no
     * group gets two extra members (13 students in groups of 5 gives 3 groups: 5, 4 and 4).
     *
     * @throws IllegalArgumentException if groupSize is zero or negative
     */
    public static int numberOfGroups(int numberOfStudents, int groupSize) {
        if (groupSize <= 0) {
            throw new IllegalArgumentException("groupSize must be positive");
        }
        int fullGroups = numberOfStudents / groupSize;
        int leftovers = numberOfStudents % groupSize;
        return leftovers > fullGroups ? fullGroups + 1 : fullGroups;
    }

    /**
     * Runs the three steps: gives exactly one role to every student, distributes them over the groups and,
     * if some students are left over, places them, without a role, one per group.
     *
     * @param configurationRoles the role of each member of a group, as configured by the teacher; a role can
     *                           appear more than once (e.g. two "Developers" per group)
     * @param candidates         every student of the unit
     * @return the roles and groups formed
     * @throws IllegalArgumentException if the configuration has no roles
     */
    public static Result distribute(List<String> configurationRoles, List<Candidate> candidates) {
        if (configurationRoles.isEmpty()) {
            throw new IllegalArgumentException("The configuration has no roles");
        }
        int groups = numberOfGroups(candidates.size(), configurationRoles.size());
        // Positive only when the students left over fit one per group; zero or negative (empty places)
        // when the students divide evenly or when one more group was formed
        int extra = candidates.size() - groups * configurationRoles.size();

        // The students left over are chosen before the roles, so the others fill the places exactly
        List<Candidate> leftovers = extra > 0
                ? candidates.stream().sorted(LEFTOVERS_FIRST).limit(extra).toList()
                : List.of();
        List<Candidate> others = candidates.stream().filter(candidate -> !leftovers.contains(candidate)).toList();

        Map<String, List<Assignment>> byRole = assignRoles(configurationRoles, groups, others);
        List<List<Assignment>> result = dealIntoGroups(groups, byRole);
        placeLeftovers(candidates, leftovers, result);
        return new Result(groups, byRole, result);
    }

    /**
     * Step 1 - roles. Gives every student exactly one role.
     * There are at most as many rounds as roles, and since every ranking contains every role and there is
     * room for every student, nobody is left without a role.
     *
     * @param configurationRoles the role of each member of a group, as configured by the teacher
     * @param groups             the number of groups
     * @param candidates         every student of the unit
     * @return the students of each role, best average first, in the teacher's role order
     */
    static Map<String, List<Assignment>> assignRoles(List<String> configurationRoles, int groups,
                                                     List<Candidate> candidates) {
        // Free places of each role, and the students placed in it (LinkedHashMap keeps the teacher's order)
        Map<String, Integer> room = new LinkedHashMap<>();
        Map<String, List<Assignment>> byRole = new LinkedHashMap<>();
        for (String role : configurationRoles) {
            if (!room.containsKey(role)) { // a repeated role adds its places again
                room.put(role, groups);
            } else {
                room.put(role, room.get(role) + groups);
            }
            byRole.putIfAbsent(role, new ArrayList<>());
        }

        // Students still without a role, in the order they are served in each round
        List<Candidate> waiting = new ArrayList<>(candidates.stream()
                .filter(Candidate::hasPreferences)
                .sorted(CANDIDATES_BY_AVERAGE)
                .toList());

        // Round x: each student still waiting asks for the x-th role of their ranking
        for (int round = 0; round < room.size() && !waiting.isEmpty(); round++) {
            List<Candidate> stillWaiting = new ArrayList<>();
            for (Candidate candidate : waiting) {
                String wanted = round < candidate.rankedRoles().size() ? candidate.rankedRoles().get(round) : null;
                if (wanted != null && room.getOrDefault(wanted, 0) > 0) {
                    room.merge(wanted, -1, Integer::sum);
                    byRole.get(wanted).add(new Assignment(candidate, wanted, round + 1));
                } else {
                    stillWaiting.add(candidate); // role full: tries the next choice in the next round
                }
            }
            waiting = stillWaiting;
        }

        // Students without preferences, plus anyone still waiting after every round. The second case should not
        // happen, because rankings are validated when submitted, but every student must still get a role
        List<Candidate> rest = new ArrayList<>(waiting);
        candidates.stream()
                .filter(candidate -> !candidate.hasPreferences())
                .sorted(Comparator.comparing(Candidate::studentNumber))
                .forEach(rest::add);
        for (Candidate candidate : rest) {
            String role = room.entrySet().stream()
                    .max(Comparator.comparingInt(Map.Entry::getValue)) // first role wins ties (teacher's order)
                    .map(Map.Entry::getKey)
                    .orElseThrow();
            room.merge(role, -1, Integer::sum);
            byRole.get(role).add(new Assignment(candidate, role, null));
        }

        // Step 2 needs each role ordered from the best to the worst average
        byRole.values().forEach(list -> list.sort(BY_AVERAGE));
        return byRole;
    }

    /**
     * Step 2 - groups. Distributes the students over the groups in a serpentine.
     *
     * @param groups the number of groups
     * @param byRole the students of each role, best average first (the result of {@link #assignRoles})
     * @return the members of each group; position 0 is group 1
     */
    static List<List<Assignment>> dealIntoGroups(int groups, Map<String, List<Assignment>> byRole) {
        List<List<Assignment>> result = new ArrayList<>();
        for (int i = 0; i < groups; i++) {
            result.add(new ArrayList<>());
        }
        // Counts the rounds across all roles, so the direction keeps alternating from one role to the next
        int round = 0;
        for (List<Assignment> students : byRole.values()) {
            // Each round takes the next "groups" students of the role (fewer in the last round if they run out)
            for (int start = 0; start < students.size(); start += groups, round++) {
                List<Assignment> chunk = students.subList(start, Math.min(start + groups, students.size()));
                List<Integer> targets = targetGroups(result, chunk.size());
                if (round % 2 == 1) {
                    targets = targets.reversed(); // odd rounds go from the last group to the first
                }
                // The best student of the round goes to the first target group, and so on
                for (int i = 0; i < chunk.size(); i++) {
                    result.get(targets.get(i)).add(chunk.get(i));
                }
            }
        }
        return result;
    }

    /**
     * Chooses which groups receive the students of a round. In a full round ({@code count} = number of
     * groups) these are all the groups; in an incomplete one, the groups with fewest members, ties going to
     * the lower group number.
     *
     * @param groups the groups formed so far
     * @param count  how many students the round has
     * @return the indexes of the chosen groups, in ascending order
     */
    private static List<Integer> targetGroups(List<List<Assignment>> groups, int count) {
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            indexes.add(i);
        }
        return indexes.stream()
                .sorted(Comparator.comparingInt((Integer i) -> groups.get(i).size()).thenComparing(i -> i))
                .limit(count)
                .sorted()
                .toList();
    }

    /**
     * Step 3 - students left over (issue #24). They get no role: roles are never shown to students, so these
     * students only join a group to balance the averages, and they never take a role from someone with a
     * higher average. They are placed best average first, each in a different group: the one whose average,
     * with them in it, is closest to the average of all the students of the unit (ties: the lower group number).
     *
     * @param candidates every student of the unit, used for the overall average
     * @param leftovers  the students left over; never more than the number of groups
     * @param groups     the groups formed in step 2; each leftover is added to one of them
     */
    static void placeLeftovers(List<Candidate> candidates, List<Candidate> leftovers, List<List<Assignment>> groups) {
        if (leftovers.isEmpty()) {
            return;
        }
        Double overall = mean(candidates.stream());
        // Groups that have not received a leftover yet
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            free.add(i);
        }
        for (Candidate candidate : leftovers.stream().sorted(CANDIDATES_BY_AVERAGE).toList()) {
            int best = free.stream()
                    .min(Comparator.comparingDouble((Integer i) -> distance(groups.get(i), candidate, overall))
                            .thenComparingInt(i -> i))
                    .orElseThrow();
            free.remove(Integer.valueOf(best));
            groups.get(best).add(new Assignment(candidate, null, null));
        }
    }

    /**
     * How far the average of a group, with the given student added, is from the overall average.
     * Safeguard only: if nobody involved has an average (not expected), the group goes last.
     */
    private static double distance(List<Assignment> group, Candidate candidate, Double overall) {
        Double average = mean(Stream.concat(group.stream().map(Assignment::candidate), Stream.of(candidate)));
        if (average == null || overall == null) {
            return Double.MAX_VALUE;
        }
        return Math.abs(average - overall);
    }

    /**
     * The mean of the students' grade averages, leaving out (not expected) missing ones;
     * null if none of them has an average.
     */
    private static Double mean(Stream<Candidate> students) {
        List<Double> averages = students.map(Candidate::gradeAverage).filter(Objects::nonNull).toList();
        return averages.isEmpty() ? null
                : averages.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }
}
