package vk;

import org.junit.jupiter.api.Test;
import vk.api.VkApiClient;
import vk.dto.*;
import vk.service.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatisticsServiceTest {
    @Test
    void selectsMaximumAndLoadsEveryPage() throws Exception {
        var api = mock(VkApiClient.class);
        var selected = new UserSearchResult(2, "Анна", "Б", null, false, null);
        var friend1 = new Friend(10, "Иван", "В", new City(99, "Уфа"), false);
        var friend2 = new Friend(11, "Пётр", "Г", null, false);
        var group = new Group(3, "Книги", null, 12L);
        when(api.friendCount(1)).thenReturn(1);
        when(api.friendCount(2)).thenReturn(2);
        when(api.friendCount(10)).thenReturn(4);
        when(api.friendCount(11)).thenReturn(8);
        when(api.friends(2, 0)).thenReturn(new FriendsResponse(2, List.of(friend1)));
        when(api.friends(2, 1)).thenReturn(new FriendsResponse(2, List.of(friend2)));
        when(api.groups(2, 0)).thenReturn(new GroupsResponse(1, List.of(group)));
        when(api.wall(2)).thenReturn(new WallResponse(0, List.of()));

        var actual = new StatisticsService(api).collect(List.of(
                new UserSearchResult(1, "Иван", "А", null, false, null), selected,
                new UserSearchResult(4, "Пётр", "Д", null, true, null),
                new UserSearchResult(5, "Олег", "Е", null, false, "deleted")));

        assertEquals(new StatisticsService.Result(new Statistics.Report(selected, new Statistics.Summary(
                new Statistics.FriendStats(2, List.of(new Statistics.CityCount(new City(99, "Уфа"), 1, 50)), 0, 6.0, 2, 2),
                new Statistics.GroupStats(1, 1, List.of(group), 12.0, group, group),
                new Statistics.PostStats(0, 0, List.of(), 0, Map.of())),
                4, 2, 0, List.of(), actual.report().generatedAt()),
                List.of(friend1, friend2), List.of(group), Map.of(10L, 4, 11L, 8)), actual);
        verify(api).friendCount(1);
        verify(api).friendCount(2);
        verify(api).friendCount(10);
        verify(api).friendCount(11);
        verify(api, never()).friendCount(4);
        verify(api, never()).friendCount(5);
        verify(api).friends(2, 0);
        verify(api).friends(2, 1);
        verify(api).groups(2, 0);
        verify(api).wall(2);
        verifyNoMoreInteractions(api);
    }
}
