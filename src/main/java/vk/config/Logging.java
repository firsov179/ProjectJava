package vk.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.*;

public final class Logging {
    private Logging() {}

    public static void setup() throws IOException {
        Files.createDirectories(Path.of("logs"));
        var handler = new FileHandler("logs/vk-api-client.log", true);
        handler.setEncoding("UTF-8");
        handler.setFormatter(new Formatter() {
            @Override
            public String format(LogRecord record) {
                return "[%1$tF %1$tT] [%2$s] [%3$s] - %4$s%n".formatted(
                        record.getMillis(), record.getLevel(), record.getLoggerName(), formatMessage(record));
            }
        });
        var root = Logger.getLogger("");
        for (var old : root.getHandlers()) root.removeHandler(old);
        root.addHandler(handler);
        root.setLevel(Level.INFO);
    }
}
