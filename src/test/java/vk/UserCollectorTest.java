package vk;

import org.junit.jupiter.api.Test;
import vk.api.VkApiClient;
import vk.dto.*;
import vk.service.UserCollector;
import java.time.Year;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserCollectorTest {
    @Test
    void removesDuplicatesAndStopsAtTarget() throws Exception {
        var api = mock(VkApiClient.class);
        var first = new UserSearchResult(1, "Иван", "А", null, false, null);
        var second = new UserSearchResult(2, "Анна", "Б", null, false, null);
        var third = new UserSearchResult(3, "Пётр", "В", null, false, null);
        var year = Map.of("birth_year", "" + Year.now().getValue());
        when(api.searchUsers(Map.of())).thenReturn(new UserSearchResponse(10000, List.of(first)));
        when(api.searchUsers(year)).thenReturn(new UserSearchResponse(3, List.of(first, second, third)));

        var actual = new UserCollector(api).collect(2);

        assertEquals(List.of(first, second), actual);
        verify(api).searchUsers(Map.of());
        verify(api).searchUsers(year);
        verifyNoMoreInteractions(api);
    }

    @Test
    void splitsCappedYearIntoMonths() throws Exception {
        var api = mock(VkApiClient.class);
        var first = new UserSearchResult(1, "Иван", "А", null, false, null);
        var second = new UserSearchResult(2, "Анна", "Б", null, false, null);
        String year = "" + Year.now().getValue();
        when(api.searchUsers(Map.of())).thenReturn(new UserSearchResponse(10000, List.of(first)));
        when(api.searchUsers(Map.of("birth_year", year))).thenReturn(new UserSearchResponse(2000, List.of(first)));
        when(api.searchUsers(Map.of("birth_year", year, "birth_month", "1")))
                .thenReturn(new UserSearchResponse(1, List.of(second)));

        var actual = new UserCollector(api).collect(2);

        assertEquals(List.of(first, second), actual);
        verify(api).searchUsers(Map.of());
        verify(api).searchUsers(Map.of("birth_year", year));
        verify(api).searchUsers(Map.of("birth_year", year, "birth_month", "1"));
        verifyNoMoreInteractions(api);
    }
}
