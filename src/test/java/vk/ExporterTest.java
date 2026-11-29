package vk;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import vk.dto.*;
import vk.export.Exporter;
import vk.service.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class ExporterTest {
    @TempDir Path directory;

    static Stream<Arguments> rows() {
        return Stream.of(
                Arguments.of("quotes_and_newline", new Object[]{1, "Имя, \"А\"\nБ", null}, "\"1\",\"Имя, \"\"А\"\"\nБ\",\"\"\r\n"),
                Arguments.of("formula", new Object[]{"=1+1", 42}, "\"'=1+1\",\"42\"\r\n"));
    }

    @ParameterizedTest(name = "{0}") @MethodSource("rows")
    void escapesCsv(String name, Object[] cells, String expected) {
        var actual = Exporter.row(cells);
        assertEquals(expected, actual);
    }

    @Test
    void savesJsonAndCsv() throws Exception {
        var result = new StatisticsService.Result(new Statistics.Report(
                new UserSearchResult(7, "Иван", "А", null, false, null),
                new Statistics.Summary(new Statistics.FriendStats(0, List.of(), 0, null, 0, 0), null, null),
                5000, 1, 0, List.of("Недоступно"), "2026-11-29T12:00:00"), List.of(), List.of(), Map.of());

        Path json = Exporter.save(result, directory, true);

        assertEquals(JsonParser.parseString("""
                {"user":{"id":7,"first_name":"Иван","last_name":"А","city":null,"is_closed":false,"deactivated":null},
                 "statistics":{"friends":{"total":0,"top_cities":[],"closed_percent":0,"average_friends":null,"sampled":0,"available":0},"groups":null,"posts":null},
                 "searched_users":5000,"checked_users":1,"unavailable_users":0,"warnings":["Недоступно"],"generated_at":"2026-11-29T12:00:00"}
                """), JsonParser.parseString(Files.readString(json)));
        assertTrue(json.getFileName().toString().matches("statistics_7_\\d{8}_\\d{6}_\\d{3}\\.json"));
        String csvName = json.getFileName().toString().replace("statistics_", "friends_").replace(".json", ".csv");
        assertEquals("ID,FirstName,LastName,City,FriendsCount\r\n", Files.readString(directory.resolve(csvName)));
        try (var files = Files.list(directory)) {
            assertEquals(Set.of(json.getFileName().toString(), csvName),
                    files.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet()));
        }
    }
}
