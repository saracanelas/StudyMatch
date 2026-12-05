package com.studymatch.studymatch.service;

import com.studymatch.studymatch.model.QuizRole;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Algorithm that forms the groups of a unit in cold start mode: without roles nor grades, from the
 * profiles of the initial quiz, so that each group is as varied as possible in profiles.
 * The strategy, with examples, is documented in docs/cold-start-groups.md.
 */
public final class ColdStartAlgorithm {

    private ColdStartAlgorithm() {}

    /**
     * A student of the unit, as the algorithm receives it.
     *
     * @param studentNumber the student number, used to break ties (lower number first)
     * @param profiles      the dominant profiles of the student's quiz (more than one when there is a tie);
     *                      empty if the student did not answer the quiz
     */
    public record Candidate(String studentNumber, Set<QuizRole> profiles) {

        /**
         * Returns true if the student answered the quiz.
         */
        boolean answeredQuiz() {
            return profiles != null && !profiles.isEmpty();
        }
    }

    /**
     * A student placed in a group.
     *
     * @param candidate the student
     * @param profile   the profile that counts for the student in this group: their profile or, with a tie, the
     *                  one the group needed most; null if the student did not answer the quiz
     */
    public record Placement(Candidate candidate, QuizRole profile) {}

    /**
     * Forms the groups: works out how many there are and their sizes, places the students who answered the quiz
     * so that each group gets different profiles, and fills the places left with the students without quiz.
     *
     * @param groupSize  the number of students per group set by the teacher
     * @param candidates every student of the unit
     * @return the members of each group; position 0 is group 1. Empty if there are no students
     * @throws IllegalArgumentException if groupSize is zero or negative
     */
    public static List<List<Placement>> formGroups(int groupSize, List<Candidate> candidates) {
        int numberOfGroups = RoleDistributionAlgorithm.numberOfGroups(candidates.size(), groupSize);
        if (numberOfGroups == 0) {
            return List.of();
        }
        int[] capacity = capacities(candidates.size(), numberOfGroups);
        List<List<Placement>> groups = new ArrayList<>();
        for (int g = 0; g < numberOfGroups; g++) {
            groups.add(new ArrayList<>());
        }
        // How many members of each profile every group already has
        List<Map<QuizRole, Integer>> profileCounts = new ArrayList<>();
        for (int g = 0; g < numberOfGroups; g++) {
            profileCounts.add(new EnumMap<>(QuizRole.class));
        }

        for (Candidate candidate : quizOrder(candidates)) {
            placeWithProfile(candidate, groups, capacity, profileCounts);
        }
        candidates.stream()
                .filter(candidate -> !candidate.answeredQuiz())
                .sorted(Comparator.comparing(Candidate::studentNumber))
                .forEach(candidate -> {
                    int group = mostFreePlaces(groups, capacity);
                    groups.get(group).add(new Placement(candidate, null));
                });
        return groups;
    }

    /**
     * The size of each group: as equal as possible, the first groups get one member more when the students do
     * not divide evenly.
     */
    static int[] capacities(int numberOfStudents, int numberOfGroups) {
        int[] capacity = new int[numberOfGroups];
        for (int g = 0; g < numberOfGroups; g++) {
            capacity[g] = numberOfStudents / numberOfGroups + (g < numberOfStudents % numberOfGroups ? 1 : 0);
        }
        return capacity;
    }

    /**
     * The order in which the students who answered the quiz are placed. First the students with a single
     * profile, starting with the most common profile (the hardest to spread over the groups); then the students
     * with a tie, who are more flexible and fill the profiles still missing. Ties by the lower student number.
     */
    static List<Candidate> quizOrder(List<Candidate> candidates) {
        List<Candidate> answered = candidates.stream().filter(Candidate::answeredQuiz).toList();
        Map<QuizRole, Long> singleProfileCount = answered.stream()
                .filter(candidate -> candidate.profiles().size() == 1)
                .collect(Collectors.groupingBy(candidate -> candidate.profiles().iterator().next(),
                        () -> new EnumMap<>(QuizRole.class), Collectors.counting()));
        Function<Candidate, QuizRole> onlyProfile = candidate -> candidate.profiles().iterator().next();

        Comparator<Candidate> singleFirst = Comparator.comparingInt(candidate -> candidate.profiles().size());
        Comparator<Candidate> commonProfileFirst = Comparator.comparingLong(candidate -> candidate.profiles().size() == 1
                ? -singleProfileCount.get(onlyProfile.apply(candidate)) : 0);
        Comparator<Candidate> profileOrder = Comparator.comparingInt(candidate -> candidate.profiles().size() == 1
                ? onlyProfile.apply(candidate).ordinal() : 0);

        return answered.stream()
                .sorted(singleFirst.thenComparing(commonProfileFirst).thenComparing(profileOrder)
                        .thenComparing(Candidate::studentNumber))
                .toList();
    }

    /**
     * Places a student who answered the quiz. Among the groups with a free place and the student's profiles,
     * chooses the pair (group, profile) where that profile is least present in the group (ideally absent),
     * then the group with most free places, then the lower group number and the first profile.
     */
    private static void placeWithProfile(Candidate candidate, List<List<Placement>> groups, int[] capacity,
                                         List<Map<QuizRole, Integer>> profileCounts) {
        int bestGroup = -1;
        QuizRole bestProfile = null;
        for (int g = 0; g < groups.size(); g++) {
            if (freePlaces(groups, capacity, g) == 0) {
                continue;
            }
            for (QuizRole profile : candidate.profiles().stream().sorted().toList()) {
                if (bestGroup == -1 || isBetter(g, profile, bestGroup, bestProfile, groups, capacity, profileCounts)) {
                    bestGroup = g;
                    bestProfile = profile;
                }
            }
        }
        // There is always a free place: the capacities add up to the number of students
        groups.get(bestGroup).add(new Placement(candidate, bestProfile));
        profileCounts.get(bestGroup).merge(bestProfile, 1, Integer::sum);
    }

    /**
     * True if placing the student in group g with the given profile is better than the best option so far.
     * Groups and profiles are visited in ascending order, so on a full tie the option found first is kept.
     */
    private static boolean isBetter(int g, QuizRole profile, int bestGroup, QuizRole bestProfile,
                                    List<List<Placement>> groups, int[] capacity,
                                    List<Map<QuizRole, Integer>> profileCounts) {
        int count = profileCounts.get(g).getOrDefault(profile, 0);
        int bestCount = profileCounts.get(bestGroup).getOrDefault(bestProfile, 0);
        if (count != bestCount) {
            return count < bestCount;
        }
        return freePlaces(groups, capacity, g) > freePlaces(groups, capacity, bestGroup);
    }

    /**
     * The group with most free places, ties going to the lower group number.
     */
    private static int mostFreePlaces(List<List<Placement>> groups, int[] capacity) {
        int best = 0;
        for (int g = 1; g < groups.size(); g++) {
            if (freePlaces(groups, capacity, g) > freePlaces(groups, capacity, best)) {
                best = g;
            }
        }
        return best;
    }

    private static int freePlaces(List<List<Placement>> groups, int[] capacity, int group) {
        return capacity[group] - groups.get(group).size();
    }
}
