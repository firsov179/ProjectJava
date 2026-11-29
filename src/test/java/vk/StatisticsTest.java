package vk;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import vk.dto.*;
import vk.service.Statistics;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class StatisticsTest {
    static Stream<Arguments> friendCases() {
        return Stream.of(
                Arguments.of("empty", List.of(), Map.of(),
                        new Statistics.FriendStats(0, List.of(), 0, null, 0, 0)),
                Arguments.of("closed_and_missing_city", List.of(
                        new Friend(1, "Иван", "А", new City(99, "Уфа"), false),
                        new Friend(2, "Анна", "Б", new City(99, "Уфа"), true),
                        new Friend(3, "Пётр", "В", null, false),
                        new Friend(4, "Ольга", "Г", new City(1, "Москва"), true)),
                        Map.of(1L, 20, 3L, 40),
                        new Statistics.FriendStats(4, List.of(
                                new Statistics.CityCount(new City(99, "Уфа"), 2, 50),
                                new Statistics.CityCount(new City(1, "Москва"), 1, 25)), 50, 30.0, 4, 2)));
    }

    @ParameterizedTest(name = "{0}") @MethodSource("friendCases")
    void friends(String name, List<Friend> friends, Map<Long, Integer> counts, Statistics.FriendStats expected) {
        var actual = Statistics.friends(friends, counts);
        assertEquals(expected, actual);
    }

    static Stream<Arguments> groupCases() {
        return Stream.of(
                Arguments.of("empty", List.of(), new Statistics.GroupStats(0, 0, List.of(), null, null, null)),
                Arguments.of("unknown_is_not_zero", List.of(
                        new Group(1, "Большая", null, 100L), new Group(2, "Малая", null, 10L),
                        new Group(3, "Неизвестная", null, null)),
                        new Statistics.GroupStats(3, 2, List.of(new Group(1, "Большая", null, 100L),
                                new Group(2, "Малая", null, 10L)), 55.0,
                                new Group(2, "Малая", null, 10L), new Group(1, "Большая", null, 100L))));
    }

    @ParameterizedTest(name = "{0}") @MethodSource("groupCases")
    void groups(String name, List<Group> groups, Statistics.GroupStats expected) {
        var actual = Statistics.groups(groups);
        assertEquals(expected, actual);
    }

    static Stream<Arguments> postCases() {
        return Stream.of(
                Arguments.of("empty", List.of(), new Statistics.PostStats(0, 0, List.of(), 0, Map.of())),
                Arguments.of("unicode_and_missing_counters", List.of(
                        new Post(1, 10, "А😀", "post", new Counter(3), new Counter(2), new Counter(1)),
                        new Post(2, 10, null, "copy", null, null, null)),
                        new Statistics.PostStats(2, 3, List.of(
                                new Post(1, 10, "А😀", "post", new Counter(3), new Counter(2), new Counter(1)),
                                new Post(2, 10, null, "copy", null, null, null)), 1, Map.of("post", 1L, "copy", 1L))));
    }

    @ParameterizedTest(name = "{0}") @MethodSource("postCases")
    void posts(String name, List<Post> posts, Statistics.PostStats expected) {
        var actual = Statistics.posts(posts);
        assertEquals(expected, actual);
    }
}
