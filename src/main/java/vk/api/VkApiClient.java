package vk.api;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import vk.config.Config;
import vk.dto.*;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class VkApiClient {
    private static final Logger LOG = Logger.getLogger(VkApiClient.class.getName());
    static final String API_URL = "https://api.vk.com/method/";
    private final String baseUrl;
    private final HttpClient http;
    private final Config config;
    private final Gson gson = new Gson();
    private long lastRequest;
    private Integer cityId;

    public VkApiClient(Config config, HttpClient http) {
        this(config, http, API_URL);
    }

    VkApiClient(Config config, HttpClient http, String baseUrl) {
        this.baseUrl = baseUrl;
        this.config = config;
        this.http = http;
    }

    public UserSearchResponse searchUsers(Map<String, String> filters) throws IOException, InterruptedException {
        var params = new TreeMap<>(filters);
        params.put("city", String.valueOf(cityId()));
        params.put("count", "1000");
        params.put("fields", "city");
        params.put("sort", "0");
        return call("users.search", params, UserSearchResponse.class);
    }

    private int cityId() throws IOException, InterruptedException {
        if (cityId != null) {
            return cityId;
        }
        if (config.cityId() > 0) {
            return config.cityId();
        }
        var cities = call("database.getCities", Map.of("country_id", "1", "q", config.cityName(),
                "count", "1000"), CitiesResponse.class);
        if (cities.items() == null) {
            throw new IOException("Не получен список городов");
        }
        var matches = cities.items().stream().filter(c -> config.cityName().equalsIgnoreCase(c.title())).toList();
        if (matches.size() != 1) {
            throw new IOException("Город не определён однозначно; укажите city.id в конфиге");
        }
        cityId = matches.get(0).id();
        return cityId;
    }

    private record CitiesResponse(int count, List<City> items) {}

    public int friendCount(long id) throws IOException, InterruptedException {
        // Без fields API возвращает ID, а не объекты Friend.
        return call("friends.get", Map.of("user_id", "" + id, "count", "1"), CountResponse.class).count();
    }

    public FriendsResponse friends(long id, int offset) throws IOException, InterruptedException {
        return call("friends.get", Map.of("user_id", "" + id, "count", "5000",
                "offset", "" + offset, "fields", "city", "order", "id"), FriendsResponse.class);
    }

    public GroupsResponse groups(long id, int offset) throws IOException, InterruptedException {
        return call("groups.get", Map.of("user_id", "" + id, "count", "1000", "offset", "" + offset,
                "extended", "1", "fields", "members_count,city"), GroupsResponse.class);
    }

    public WallResponse wall(long id) throws IOException, InterruptedException {
        return call("wall.get", Map.of("owner_id", "" + id, "count", "100", "filter", "all"), WallResponse.class);
    }

    private <T> T call(String method, Map<String, String> parameters, Class<T> type)
            throws IOException, InterruptedException {
        var params = new TreeMap<>(parameters);
        params.put("v", config.version());
        String url = baseUrl + method;
        // Формируем строку для лога до добавления токена.
        String safeUrl = url + "?" + encode(params);
        params.put("access_token", config.token());
        var request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(config.timeoutSeconds()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encode(params))).build();
        for (int attempt = 0; attempt < 3; attempt++) {
            long elapsed = (System.nanoTime() - lastRequest) / 1_000_000;
            if (elapsed < config.delayMillis()) {
                Thread.sleep(config.delayMillis() - elapsed);
            }
            lastRequest = System.nanoTime();
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (IOException e) {
                LOG.warning("POST " + safeUrl + " (" + millisSince(lastRequest) + "ms, HTTP unavailable, 0 chars)");
                throw new IOException("Не удалось выполнить HTTP-запрос к VK");
            }
            LOG.info("POST " + safeUrl + " (" + millisSince(lastRequest) + "ms, HTTP "
                    + response.statusCode() + ", " + response.body().length() + " chars)");
            if (response.statusCode() == 429 || response.statusCode() >= 500) {
                if (attempt < 2) {
                    Thread.sleep(1000L * (attempt + 1));
                    continue;
                }
            }
            if (response.statusCode() != 200) {
                throw new IOException("VK вернул HTTP " + response.statusCode());
            }
            try {
                var body = JsonParser.parseString(response.body()).getAsJsonObject();
                if (body.has("error")) {
                    var error = body.getAsJsonObject("error");
                    int code = error.get("error_code").getAsInt();
                    String message = error.get("error_msg").getAsString()
                            .replace(config.token(), "[hidden]").replaceAll("[\\r\\n]", " ");
                    LOG.warning("VK API [" + code + "]: " + message);
                    if (code == 6 && attempt < 2) {
                        Thread.sleep(1000L * (attempt + 1));
                        continue;
                    }
                    throw new VkException(code, message);
                }
                if (!body.has("response") || body.get("response").isJsonNull()) {
                    throw new IOException("В ответе VK нет поля response");
                }
                return gson.fromJson(body.get("response"), type);
            } catch (JsonParseException | IllegalStateException | NullPointerException e) {
                throw new IOException("Некорректный JSON в ответе VK");
            }
        }
        throw new IOException("VK не ответил после трёх попыток");
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static String encode(Map<String, String> params) {
        return params.entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
    }

    private record CountResponse(int count) {}
}
