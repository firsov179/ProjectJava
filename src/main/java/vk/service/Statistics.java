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
        var cityCounts = friends.stream()
                .filter(friend -> friend.city() != null)
                .collect(Collectors.groupingBy(Friend::city, Collectors.counting()));

        var topCities = cityCounts.entrySet().stream()
                .map(entry -> new CityCount(entry.getKey(), entry.getValue(), percent(entry.getValue(), friends.size())))
                .sorted(Comparator.comparingLong(CityCount::count).reversed()
                        .thenComparingInt(city -> city.city().id()))
                .limit(5)
                .toList();

        long closed = friends.stream().filter(Friend::isClosed).count();
        // Недоступных пропускаем внутри первой полусотни, не заменяя их следующими друзьями.
        var sample = friends.stream()
                .limit(50)
                .map(friend -> counts.get(friend.id()))
                .filter(Objects::nonNull)
                .toList();
        Double average = sample.isEmpty() ? null : sample.stream().mapToInt(Integer::intValue).average().orElseThrow();

        return new FriendStats(friends.size(), topCities, percent(closed, friends.size()),
                average, Math.min(50, friends.size()), sample.size());
    }

    public static GroupStats groups(List<Group> groups) {
        var known = groups.stream()
                .filter(group -> group.membersCount() != null)
                .toList();
        if (known.isEmpty()) {
            return new GroupStats(groups.size(), 0, List.of(), null, null, null);
        }

        var bySize = Comparator.comparingLong(Group::membersCount);
        var topGroups = known.stream()
                .sorted(bySize.reversed().thenComparingLong(Group::id))
                .limit(10)
                .toList();
        double average = known.stream().mapToLong(Group::membersCount).average().orElseThrow();
        var bySizeAndId = bySize.thenComparingLong(Group::id);
        Group smallest = Collections.min(known, bySizeAndId);
        Group largest = Collections.max(known, bySizeAndId);
        return new GroupStats(groups.size(), known.size(), topGroups, average, smallest, largest);
    }

    public static PostStats posts(List<Post> posts) {
        double averageActivity = posts.stream().mapToLong(Post::activity).average().orElse(0);
        var topPosts = posts.stream()
                .sorted(Comparator.comparingLong(Post::activity).reversed().thenComparingLong(Post::id))
                .limit(3)
                .toList();
        double averageLength = posts.stream().mapToInt(Post::textLength).average().orElse(0);
        var types = posts.stream().collect(Collectors.groupingBy(
                post -> post.postType() == null ? "unknown" : post.postType(),
                TreeMap::new, Collectors.counting()));

        return new PostStats(posts.size(), averageActivity, topPosts, averageLength, types);
    }

    private static double percent(long part, int total) {
        return total == 0 ? 0 : 100.0 * part / total;
    }
}
