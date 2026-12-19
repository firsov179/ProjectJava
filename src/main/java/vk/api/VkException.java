package vk.api;

public class VkException extends RuntimeException {
    private final int code;

    public VkException(int code, String message) {
        super("VK API [" + code + "]: " + message);
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean unavailableProfile() {
        return code == 15 || code == 18 || code == 30;
    }
}
