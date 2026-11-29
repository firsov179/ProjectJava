package vk.dto;

import com.google.gson.annotations.SerializedName;

public record Group(long id, String name, City city, @SerializedName("members_count") Long membersCount) {}
