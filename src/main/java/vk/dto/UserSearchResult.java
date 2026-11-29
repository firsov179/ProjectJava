package vk.dto;

import com.google.gson.annotations.SerializedName;

public record UserSearchResult(
        long id,
        @SerializedName("first_name") String firstName,
        @SerializedName("last_name") String lastName,
        City city,
        @SerializedName("is_closed") boolean isClosed,
        String deactivated
) {}
