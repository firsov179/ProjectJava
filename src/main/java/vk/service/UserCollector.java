package vk.service;

import vk.api.VkApiClient;
import vk.dto.UserSearchResult;
import java.io.IOException;
import java.time.Year;
import java.util.*;

public class UserCollector {
    private final VkApiClient api;

    public UserCollector(VkApiClient api) {
        this.api = api;
    }

    public List<UserSearchResult> collect(int minimum) throws IOException, InterruptedException {
        var users = new LinkedHashMap<Long, UserSearchResult>();
        add(users, Map.of(), minimum);
        // Один поиск ограничен тысячей результатов. Разбиваем его по дате рождения,
        // а ID храним отдельно: один человек может попасть в несколько запросов.
        for (int year = Year.now().getValue(); year >= 1900 && users.size() < minimum; year--) {
            var filters = Map.of("birth_year", "" + year);
            int count = add(users, filters, minimum);
            if (count >= 1000) {
                for (int month = 1; month <= 12 && users.size() < minimum; month++) {
                    var monthFilters = Map.of("birth_year", "" + year, "birth_month", "" + month);
                    if (add(users, monthFilters, minimum) >= 1000) {
                        for (int day = 1; day <= 31 && users.size() < minimum; day++) {
                            add(users, Map.of("birth_year", "" + year, "birth_month", "" + month,
                                    "birth_day", "" + day), minimum);
                        }
                    }
                }
            }
            System.out.println("Найдено пользователей: " + users.size());
        }
        if (users.size() < minimum) {
            throw new IOException("Удалось найти только " + users.size()
                    + " разных пользователей; требуется " + minimum + ". Проверьте город и доступ к поиску.");
        }
        return List.copyOf(users.values());
    }

    private int add(Map<Long, UserSearchResult> users, Map<String, String> filters, int minimum)
            throws IOException, InterruptedException {
        var response = api.searchUsers(filters);
        if (response.items() == null) {
            throw new IOException("В users.search отсутствует items");
        }
        for (var user : response.items()) {
            if (users.size() >= minimum) {
                break;
            }
            users.putIfAbsent(user.id(), user);
        }
        return response.count();
    }
}
