package vk;

import vk.service.Statistics;

public final class ConsoleReport {
    private ConsoleReport() {}

    public static void print(Statistics.Report report) {
        var user = report.user();
        System.out.printf("%nСтатистика: %s %s (id: %d)%n", user.firstName(), user.lastName(), user.id());
        System.out.printf("Выборка: %d, проверено: %d, недоступно: %d%n",
                report.searchedUsers(), report.checkedUsers(), report.unavailableUsers());
        var friends = report.statistics().friends();
        System.out.printf("%n[ДРУЗЬЯ]%nВсего: %d%nЗакрытых профилей: %.1f%%%n", friends.total(), friends.closedPercent());
        System.out.println("Топ-5 городов:");
        friends.topCities().forEach(c -> System.out.printf("  %s: %d (%.1f%%)%n", c.city().title(), c.count(), c.percent()));
        System.out.printf("Среднее число друзей у первых %d: %s (доступно %d)%n",
                friends.sampled(), decimal(friends.averageFriends()), friends.available());
        var groups = report.statistics().groups();
        System.out.println("\n[ГРУППЫ]");
        if (groups == null) {
            System.out.println("Данные недоступны");
        } else {
            System.out.printf("Всего: %d%nСредний размер: %s (известен у %d групп)%n",
                    groups.total(), decimal(groups.averageSize()), groups.knownSizes());
            if (groups.smallest() != null) {
                System.out.printf("Самая маленькая: %s (%d)%nСамая большая: %s (%d)%n",
                        groups.smallest().name(), groups.smallest().membersCount(),
                        groups.largest().name(), groups.largest().membersCount());
            }
            System.out.println("Топ-10 групп:");
            groups.topGroups().forEach(g -> System.out.printf("  %s: %d%n", g.name(), g.membersCount()));
        }
        var posts = report.statistics().posts();
        System.out.println("\n[ПОСТЫ]");
        if (posts == null) {
            System.out.println("Данные недоступны");
        } else {
            System.out.printf("Последних записей: %d%nСредняя активность: %.1f%nСредняя длина текста: %.1f%n",
                    posts.total(), posts.averageActivity(), posts.averageTextLength());
            System.out.println("Топ-3 поста:");
            posts.topPosts().forEach(p -> System.out.printf("  https://vk.com/wall%d_%d: %d реакций%n",
                    p.ownerId(), p.id(), p.activity()));
            System.out.println("Типы постов: " + posts.types());
        }
        report.warnings().forEach(w -> System.out.println("Примечание: " + w));
    }

    private static String decimal(Double value) {
        return value == null ? "нет данных" : "%.1f".formatted(value);
    }
}
