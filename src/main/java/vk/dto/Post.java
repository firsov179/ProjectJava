package vk.dto;

import com.google.gson.annotations.SerializedName;

public record Post(
        long id,
        @SerializedName("owner_id") long ownerId,
        String text,
        @SerializedName("post_type") String postType,
        Counter likes,
        Counter reposts,
        Counter comments
) {
    public int textLength() {
        // Один эмодзи может занимать два char в Java.
        return text == null ? 0 : text.codePointCount(0, text.length());
    }

    public long activity() {
        return (likes == null ? 0 : likes.count())
                + (reposts == null ? 0 : reposts.count())
                + (comments == null ? 0 : comments.count());
    }
}
