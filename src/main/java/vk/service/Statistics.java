package vk.service;

import vk.dto.*;
import java.util.*;
import java.util.stream.Collectors;

public final class Statistics {
    private Statistics() {}

    public record CityCount(City city, long count, double percent) {}
    public record FriendStats(int total, List<CityCount> topCities, double closedPercent,
                              Double averageFriends, int sampled, int available) {}
    public record GroupStats(int total, int knownSizes, List<Group> topGroups,
                             Double averageSize, Group smallest, Group largest) {}
    public record PostStats(int total, double averageActivity, List<Post> topPosts,
                            double averageTextLength, Map<String, Long> types) {}
    public record Summary(FriendStats friends, GroupStats groups, PostStats posts) {}
    public record Report(UserSearchResult user, Summary statistics, int searchedUsers,
                         int checkedUsers, int unavailableUsers, List<String> warnings, String generatedAt) {}

    public static FriendStats friends(List<Friend> friends, Map<Long, Integer> counts) {
        var top = friends.stream().filter(f -> f.city() != null)
                .collect(Collectors.groupingBy(Friend::city, Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<City, Long>comparingByValue().reversed()
                        .thenComparingInt(e -> e.getKey().id()))
                .limit(5).map(e -> new CityCount(e.getKey(), e.getValue(), percent(e.getValue(), friends.size())))
                .toList();
        var sample = friends.stream().limit(50).map(f -> counts.get(f.id())).filter(Objects::nonNull).toList();
        return new FriendStats(friends.size(), top,
                percent(friends.stream().filter(Friend::isClosed).count(), friends.size()),
                sample.isEmpty() ? null : sample.stream().mapToInt(Integer::intValue).average().orElseThrow(),
                Math.min(50, friends.size()), sample.size());
    }

    public static GroupStats groups(List<Group> groups) {
        var known = groups.stream().filter(g -> g.membersCount() != null)
                .sorted(Comparator.comparingLong((Group g) -> g.membersCount()).thenComparingLong(Group::id)).toList();
        return new GroupStats(groups.size(), known.size(), known.stream()
                .sorted(Comparator.comparingLong((Group g) -> g.membersCount()).reversed().thenComparingLong(Group::id))
                .limit(10).toList(),
                known.isEmpty() ? null : known.stream().mapToLong(Group::membersCount).average().orElseThrow(),
                known.isEmpty() ? null : known.get(0), known.isEmpty() ? null : known.get(known.size() - 1));
    }

    public static PostStats posts(List<Post> posts) {
        return new PostStats(posts.size(), posts.stream().mapToLong(Post::activity).average().orElse(0),
                posts.stream().sorted(Comparator.comparingLong(Post::activity).reversed().thenComparingLong(Post::id))
                        .limit(3).toList(),
                posts.stream().mapToInt(p -> p.text() == null ? 0 : p.text().codePointCount(0, p.text().length()))
                        .average().orElse(0),
                posts.stream().collect(Collectors.groupingBy(p -> p.postType() == null ? "unknown" : p.postType(),
                        TreeMap::new, Collectors.counting())));
    }

    private static double percent(long part, int total) { return total == 0 ? 0 : 100.0 * part / total; }
}
