package com.studymatch.studymatch.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Algorithm that forms the groups of a unit in four steps.
 * The strategy, with examples, is documented in docs/role-distribution.md.
 */
public final class RoleDistributionAlgorithm {


    private RoleDistributionAlgorithm() {}

    /**
     * A student of the unit, as the algorithm receives it, i.e. only the data needed to give them
     * a role and place them in a group.
     *
     * @param studentNumber the student number, used to break ties (lower number first)
     * @param gradeAverage  the student's grade average. Every student is expected to have one, because this
     *                      algorithm is only used once there are grades (is however prepared to deal with exceptions)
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
     * @param role           the role given to the student; null for a student left over
     * @param preferenceRank where that role was in the student's ranking, 1,2,3, etc,
     *                       or null if the role was not chosen from the ranking
     */
    public record Assignment(Candidate candidate, String role, Integer preferenceRank) {}

    /**
     * What the algorithm returns.
     *
     * @param numberOfGroups how many groups were formed
     * @param studentsByRole the students of each role, best average first; the roles keep the teacher's order.
     *                       The students left over have no role, so they are not here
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
     */
    static final Comparator<Candidate> LEFTOVERS_FIRST = Comparator
            .comparing(Candidate::hasPreferences) // false (no preferences) comes first
            .thenComparing(CANDIDATES_BY_AVERAGE.reversed());

    /**
     * Number of groups for the given number of students.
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
     * Runs the four steps: gives exactly one role to every student, distributes them over the groups,
     * places the students left over (if any), without a role, one per group, and balances the groups.
     *
     * @param configurationRoles the role of each member of a group, as configured by the teacher; a role can
     *                           appear more than once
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
        balanceGroups(result);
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
     * Step 3 - students left over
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
     * Step 4 - balance.
     * A swap improves the balance if it lowers the difference between the best and the worst group average
     * or, with the same difference, brings the group averages closer to the overall average.
     * The groups and students are always tried in the same order, so the result stays
     * deterministic, and since every swap strictly improves the balance, it always stops. The result is the
     * best that single swaps can reach, not always the best possible combination.
     *
     * @param groups the groups formed in the previous steps; members are swapped in place
     */
    static void balanceGroups(List<List<Assignment>> groups) {
        int size = groups.size();
        // Sum and count of the known averages of each group, updated on every swap
        double[] sums = new double[size];
        int[] counts = new int[size];
        for (int g = 0; g < size; g++) {
            for (Assignment member : groups.get(g)) {
                add(sums, counts, g, member, 1);
            }
        }
        // Only used to break ties; 0 in the (not expected) case of nobody having an average
        Double overallAverage = mean(groups.stream().flatMap(List::stream).map(Assignment::candidate));
        double overall = overallAverage == null ? 0 : overallAverage;
        Totals totals = new Totals(sums, counts, overall);

        boolean improved = true;
        while (improved) {
            improved = false;
            for (int first = 0; first < size; first++) {
                for (int second = first + 1; second < size; second++) {
                    improved |= trySwapsBetween(groups, first, second, totals);
                }
            }
        }
    }

    /**
     * Tries every swap between the members of two groups, in order, keeping the ones that improve the balance.
     *
     * @return true if at least one swap was kept
     */
    private static boolean trySwapsBetween(List<List<Assignment>> groups, int first, int second, Totals totals) {
        boolean swapped = false;
        for (int i = 0; i < groups.get(first).size(); i++) {
            for (int j = 0; j < groups.get(second).size(); j++) {
                swapped |= trySwap(groups, first, i, second, j, totals);
            }
        }
        return swapped;
    }

    /**
     * Tries to swap member i of group first with member j of group second. Only students of the same role are
     * swapped, and only if the swap improves the balance; otherwise the sums and counts are restored.
     *
     * @return true if the swap was kept
     */
    private static boolean trySwap(List<List<Assignment>> groups, int first, int i, int second, int j,
                                   Totals totals) {
        Assignment x = groups.get(first).get(i);
        Assignment y = groups.get(second).get(j);
        if (!Objects.equals(x.role(), y.role())) {
            return false; // only students of the same role are swapped
        }
        Balance before = totals.balance();
        totals.move(x, first, second);
        totals.move(y, second, first);
        if (!totals.balance().isBetterThan(before)) { // undo
            totals.move(x, second, first);
            totals.move(y, first, second);
            return false;
        }
        groups.get(first).set(i, y);
        groups.get(second).set(j, x);
        return true;
    }

    /**
     * The running totals of the balancing step: sum and count of the known averages of each group (updated on
     * every swap) and the overall average, used to break ties.
     */
    private static final class Totals {
        private final double[] sums;
        private final int[] counts;
        private final double overall;

        Totals(double[] sums, int[] counts, double overall) {
            this.sums = sums;
            this.counts = counts;
            this.overall = overall;
        }

        Balance balance() {
            return Balance.of(sums, counts, overall);
        }

        void move(Assignment member, int from, int to) {
            moveBetween(sums, counts, member, from, to);
        }
    }

    /**
     * Determines the balance of the groups. The difference between the best and the worst group average and, to
     * break ties, the sum of the squared distances of the group averages to the overall average.
     * Groups where nobody has an average (not expected) are left out.
     */
    private record Balance(double spread, double deviation) {

        /** Differences smaller than this are rounding errors, not improvements. */
        private static final double EPSILON = 1e-9;

        static Balance of(double[] sums, int[] counts, double overall) {
            double best = Double.NEGATIVE_INFINITY;
            double worst = Double.POSITIVE_INFINITY;
            double deviation = 0;
            for (int g = 0; g < sums.length; g++) {
                if (counts[g] == 0) {
                    continue;
                }
                double average = sums[g] / counts[g];
                best = Math.max(best, average);
                worst = Math.min(worst, average);
                deviation += (average - overall) * (average - overall);
            }
            return new Balance(best == Double.NEGATIVE_INFINITY ? 0 : best - worst, deviation);
        }

        boolean isBetterThan(Balance other) {
            if (spread < other.spread - EPSILON) {
                return true;
            }
            return Math.abs(spread - other.spread) <= EPSILON && deviation < other.deviation - EPSILON;
        }
    }

    /**
     * Moves a member's average from one group's sum and count to another's (nothing if they have no average).
     */
    private static void moveBetween(double[] sums, int[] counts, Assignment member, int from, int to) {
        add(sums, counts, from, member, -1);
        add(sums, counts, to, member, 1);
    }

    /**
     * Adds (sign 1) or removes (sign -1) a member's average from a group's sum and count.
     */
    private static void add(double[] sums, int[] counts, int group, Assignment member, int sign) {
        Double average = member.candidate().gradeAverage();
        if (average != null) {
            sums[group] += sign * average;
            counts[group] += sign;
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
