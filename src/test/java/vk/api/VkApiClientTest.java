package vk.api;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import vk.config.Config;
import vk.dto.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class VkApiClientTest {
    private record Request(String method, String path, List<String> contentType, String body) {}

    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;

    private VkApiClient mockVk(String json) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
                requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                        exchange.getRequestHeaders().get("Content-Type"), body));
                byte[] response = json.getBytes(UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        var config = new Config("test-token", "5.199", 99, "Уфа", 5000, 0, 30, Path.of("exports"), true);
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/method/";
        return new VkApiClient(config, HttpClient.newHttpClient(), url);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    interface Operation {
        Object call(VkApiClient api) throws Exception;
    }

    static Stream<Arguments> responses() {
        return Stream.of(
                Arguments.of("search", (Operation) api -> api.searchUsers(Map.of("birth_year", "2000")), "users.search",
                        "access_token=test-token&birth_year=2000&city=99&count=1000&fields=city&sort=0&v=5.199",
                        "{\"count\":1,\"items\":[{\"id\":7,\"first_name\":\"Иван\",\"last_name\":\"А\",\"is_closed\":true,\"city\":{\"id\":99,\"title\":\"Уфа\"}}]}",
                        new UserSearchResponse(1, List.of(new UserSearchResult(7, "Иван", "А", new City(99, "Уфа"), true, null)))),
                Arguments.of("friends", (Operation) api -> api.friends(7, 5000), "friends.get",
                        "access_token=test-token&count=5000&fields=city&offset=5000&order=id&user_id=7&v=5.199",
                        "{\"count\":0,\"items\":[]}", new FriendsResponse(0, List.of())),
                Arguments.of("count_from_ids", (Operation) api -> api.friendCount(7), "friends.get",
                        "access_token=test-token&count=1&user_id=7&v=5.199",
                        "{\"count\":123,\"items\":[42]}", 123),
                Arguments.of("groups", (Operation) api -> api.groups(7, 1000), "groups.get",
                        "access_token=test-token&count=1000&extended=1&fields=members_count%2Ccity&offset=1000&user_id=7&v=5.199",
                        "{\"count\":1,\"items\":[{\"id\":3,\"name\":\"Книги\",\"members_count\":12}]}",
                        new GroupsResponse(1, List.of(new Group(3, "Книги", null, 12L)))),
                Arguments.of("wall", (Operation) api -> api.wall(7), "wall.get",
                        "access_token=test-token&count=100&filter=all&owner_id=7&v=5.199",
                        "{\"count\":1,\"items\":[{\"id\":5,\"owner_id\":7,\"text\":\"Привет\",\"post_type\":\"post\",\"likes\":{\"count\":2}}]}",
                        new WallResponse(1, List.of(new Post(5, 7, "Привет", "post", new Counter(2), null, null)))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("responses")
    void sendsParametersAndParsesResponse(String name, Operation operation, String method, String body,
                                         String json, Object expected) throws Exception {
        var api = mockVk("{\"response\":" + json + "}");

        var actual = operation.call(api);

        assertEquals(expected, actual);
        assertEquals("https://api.vk.com/method/", VkApiClient.API_URL);
        assertEquals(List.of(new Request("POST", "/method/" + method,
                List.of("application/x-www-form-urlencoded"), body)), requests);
    }

    @Test
    void apiErrorDoesNotExposeTokenOrRetryAuthorization() throws Exception {
        var api = mockVk("{\"error\":{\"error_code\":5,\"error_msg\":\"Invalid test-token\"}}");

        var error = assertThrows(VkException.class, () -> api.friendCount(7));

        assertEquals("VK API [5]: Invalid [hidden]", error.getMessage());
        assertEquals(5, error.code());
        assertEquals(List.of(new Request("POST", "/method/friends.get",
                List.of("application/x-www-form-urlencoded"), "access_token=test-token&count=1&user_id=7&v=5.199")),
                requests);
    }
}
