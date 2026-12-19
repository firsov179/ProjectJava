package vk.export;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.GsonBuilder;
import vk.service.StatisticsService;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

public final class Exporter {
    private Exporter() {}

    public static Path save(StatisticsService.Result result, Path directory, boolean csv) throws IOException {
        Files.createDirectories(directory);
        String suffix = result.report().user().id() + "_"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        var gson = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping()
                .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
        Path json = directory.resolve("statistics_" + suffix + ".json");
        Files.writeString(json, gson.toJson(result.report()), StandardOpenOption.CREATE_NEW);
        if (csv) {
            var friends = new StringBuilder("ID,FirstName,LastName,City,FriendsCount\r\n");
            result.friends().forEach(f -> friends.append(row(f.id(), f.firstName(), f.lastName(),
                    f.city() == null ? null : f.city().title(), result.friendCounts().get(f.id()))));
            Files.writeString(directory.resolve("friends_" + suffix + ".csv"), friends, StandardOpenOption.CREATE_NEW);
            if (result.report().statistics().groups() != null) {
                var groups = new StringBuilder("ID,Name,City,MembersCount\r\n");
                result.groups().forEach(g -> groups.append(row(g.id(), g.name(),
                        g.city() == null ? null : g.city().title(), g.membersCount())));
                Files.writeString(directory.resolve("groups_" + suffix + ".csv"), groups, StandardOpenOption.CREATE_NEW);
            }
        }
        return json;
    }

    public static String row(Object... cells) {
        return java.util.Arrays.stream(cells).map(value -> {
            String text = value == null ? "" : value.toString();
            // Не даём Excel принять имя или название группы за формулу.
            if (value instanceof String && text.matches("^[=+@\\-\\t\\r].*")) {
                text = "'" + text;
            }
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }).collect(Collectors.joining(",")) + "\r\n";
    }
}
