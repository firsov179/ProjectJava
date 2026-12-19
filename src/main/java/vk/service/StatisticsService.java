package vk.service;

import vk.api.*;
import vk.dto.*;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;

public class StatisticsService {
    private final VkApiClient api;

    public StatisticsService(VkApiClient api) {
        this.api = api;
    }

    public record Result(Statistics.Report report, List<Friend> friends, List<Group> groups,
                         Map<Long, Integer> friendCounts) {}

    public Result collect(List<UserSearchResult> users) throws IOException, InterruptedException {
        var counts = new HashMap<Long, Integer>();
        var warnings = new ArrayList<String>();
        int unavailable = 0;
        var candidates = users.stream().filter(u -> !u.isClosed() && u.deactivated() == null).toList();
        for (var user : candidates) {
            try {
                counts.put(user.id(), api.friendCount(user.id()));
            } catch (VkException e) {
                if (!e.unavailableProfile()) {
                    throw e;
                }
                unavailable++;
            }
            if ((counts.size() + unavailable) % 100 == 0) {
                System.out.println("Проверено открытых профилей: " + (counts.size() + unavailable) + "/" + candidates.size());
            }
        }
        var selected = candidates.stream().filter(u -> counts.containsKey(u.id()))
                .max(Comparator.comparingInt((UserSearchResult u) -> counts.get(u.id()))
                        .thenComparingLong(u -> -u.id()))
                .orElseThrow(() -> new IOException("Нет открытых пользователей с доступным списком друзей"));
        if (unavailable > 0) {
            warnings.add("Не удалось сравнить число друзей у " + unavailable + " открытых профилей");
        }
        var friends = loadFriends(selected.id());
        var sampleCounts = new HashMap<Long, Integer>();
        for (var friend : friends.stream().limit(50).toList()) {
            if (friend.isClosed()) {
                continue;
            }
            try {
                Integer count = counts.get(friend.id());
                sampleCounts.put(friend.id(), count == null ? api.friendCount(friend.id()) : count);
            } catch (VkException e) {
                if (!e.unavailableProfile()) {
                    throw e;
                }
            }
        }
        if (sampleCounts.size() < Math.min(50, friends.size())) {
            warnings.add("Среднее число друзей рассчитано только по доступным профилям из первых 50 (порядок по ID)");
        }
        List<Group> groups = List.of();
        Statistics.GroupStats groupStats = null;
        try {
            groups = loadGroups(selected.id());
            groupStats = Statistics.groups(groups);
            if (groupStats.knownSizes() != groups.size()) {
                warnings.add("Размер части групп недоступен; они исключены из расчёта размеров");
            }
        } catch (VkException e) {
            if (!e.unavailableProfile()) {
                throw e;
            }
            warnings.add("Список групп недоступен: " + e.getMessage());
        }
        Statistics.PostStats postStats = null;
        try {
            var wall = api.wall(selected.id());
            if (wall.items() == null) {
                throw new IOException("В wall.get отсутствует items");
            }
            postStats = Statistics.posts(wall.items().stream().limit(100).toList());
        } catch (VkException e) {
            if (!e.unavailableProfile()) {
                throw e;
            }
            warnings.add("Стена недоступна: " + e.getMessage());
        }
        var report = new Statistics.Report(selected,
                new Statistics.Summary(Statistics.friends(friends, sampleCounts), groupStats, postStats),
                users.size(), counts.size(), unavailable, List.copyOf(warnings), LocalDateTime.now().toString());
        return new Result(report, friends, groups, Map.copyOf(sampleCounts));
    }

    private List<Friend> loadFriends(long id) throws IOException, InterruptedException {
        var friends = new LinkedHashMap<Long, Friend>();
        int offset = 0;
        while (true) {
            var page = api.friends(id, offset);
            if (page.items() == null) {
                throw new IOException("В friends.get отсутствует items");
            }
            if (offset < page.count() && page.items().isEmpty()) {
                throw new IOException("Список друзей оборвался до конца");
            }
            page.items().forEach(f -> friends.putIfAbsent(f.id(), f));
            offset += page.items().size();
            if (offset >= page.count()) {
                break;
            }
        }
        return friends.values().stream().sorted(Comparator.comparingLong(Friend::id)).toList();
    }

    private List<Group> loadGroups(long id) throws IOException, InterruptedException {
        var groups = new LinkedHashMap<Long, Group>();
        int offset = 0;
        while (true) {
            var page = api.groups(id, offset);
            if (page.items() == null) {
                throw new IOException("В groups.get отсутствует items");
            }
            if (offset < page.count() && page.items().isEmpty()) {
                throw new IOException("Список групп оборвался до конца");
            }
            page.items().forEach(g -> groups.putIfAbsent(g.id(), g));
            offset += page.items().size();
            if (offset >= page.count()) {
                break;
            }
        }
        return List.copyOf(groups.values());
    }
}
