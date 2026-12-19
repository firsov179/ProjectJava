package vk.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record Config(String token, String version, int cityId, String cityName, int minimumUsers,
                     long delayMillis, int timeoutSeconds, Path exportDirectory, boolean csv) {
    public static Config load(Path path) throws IOException {
        var p = new Properties();
        try (var reader = Files.newBufferedReader(path)) {
            p.load(reader);
        }
        String token = p.getProperty("vk.api.token", "").trim();
        if (token.isEmpty()) {
            throw new IllegalArgumentException("Заполните vk.api.token в конфиге");
        }
        return new Config(token, p.getProperty("vk.api.version", "5.199"),
                number(p, "city.id", "0", 0), p.getProperty("city.name", "Уфа"), number(p, "users.minimum", "5000", 5000),
                number(p, "request.delay.ms", "350", 350),
                number(p, "request.timeout.seconds", "30", 1),
                Path.of(p.getProperty("export.directory", "exports")),
                Boolean.parseBoolean(p.getProperty("export.csv", "true")));
    }

    private static int number(Properties p, String key, String fallback, int minimum) {
        try {
            int value = Integer.parseInt(p.getProperty(key, fallback).trim());
            if (value >= minimum) {
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(key + " должен быть целым числом не меньше " + minimum);
    }

    @Override
    public String toString() {
        return "Config[cityId=" + cityId + ", version=" + version + "]";
    }
}
