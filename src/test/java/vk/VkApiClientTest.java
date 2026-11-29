package vk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.ArgumentCaptor;
import vk.api.*;
import vk.config.Config;
import vk.dto.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Flow;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VkApiClientTest {
    interface Operation { Object call(VkApiClient api) throws Exception; }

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

    @ParameterizedTest(name = "{0}") @MethodSource("responses")
    void sendsParametersAndParsesResponse(String name, Operation operation, String method, String body,
                                         String json, Object expected) throws Exception {
        var http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"response\":" + json + "}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var api = new VkApiClient(config(), http);

        var actual = operation.call(api);

        assertEquals(expected, actual);
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any(HttpResponse.BodyHandler.class));
        verifyNoMoreInteractions(http);
        assertEquals("https://api.vk.com/method/" + method, request.getValue().uri().toString());
        assertEquals("POST", request.getValue().method());
        assertEquals(body, requestBody(request.getValue()));
        assertEquals(Map.of("Content-Type", List.of("application/x-www-form-urlencoded")), request.getValue().headers().map());
    }

    @Test
    void apiErrorDoesNotExposeTokenOrRetryAuthorization() throws Exception {
        var http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"error\":{\"error_code\":5,\"error_msg\":\"Invalid test-token\"}}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var api = new VkApiClient(config(), http);

        var error = assertThrows(VkException.class, () -> api.friendCount(7));

        assertEquals("VK API [5]: Invalid [hidden]", error.getMessage());
        assertEquals(5, error.code());
        verify(http, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        verifyNoMoreInteractions(http);
    }

    private static Config config() {
        return new Config("test-token", "5.199", 99, "Уфа", 5000, 0, 30, Path.of("exports"), true);
    }

    private static String requestBody(HttpRequest request) {
        var bytes = new java.io.ByteArrayOutputStream();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer buffer) {
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
            public void onError(Throwable error) { throw new AssertionError(error); }
            public void onComplete() {}
        });
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
