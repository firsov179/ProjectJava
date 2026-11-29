package vk;

import vk.api.*;
import vk.config.*;
import vk.export.Exporter;
import vk.service.*;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;

public class Main {
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--help")) {
            System.out.println("""
                    VK API: статистика пользователя с наибольшим числом друзей в выборке.
                    Вариант 3 (Фирсов): Уфа.

                    Сборка и тесты: mvn clean verify
                    Настройка: cp config.example.properties config.properties
                    Заполните в config.properties пользовательский токен. Город уже указан: Уфа.
                    Запуск: java -jar target/vk-api-client-1.0.jar [путь к config.properties]

                    Методы: users.search, friends.get, groups.get, wall.get.
                    ID города определяется через database.getCities (либо задаётся в city.id).
                    Поиск собирает минимум 5000 разных ID, разбивая запросы по дате рождения.
                    Проверка числа друзей может занять около получаса или больше.
                    Нужен пользовательский токен с доступом к этим методам.
                    Закрытые и удалённые профили не участвуют в выборе пользователя.

                    Статистика считается через Stream API, сохраняется в JSON и CSV.
                    CSV: число друзей заполнено только для доступных профилей из первых 50.
                    Недоступные размеры групп не входят в среднее; пропуски указаны в отчёте.
                    Логи: logs/vk-api-client.log. Выгрузки: exports/.
                    Токен, логи и выгрузки исключены из Git.
                    """);
            return;
        }
        if (args.length > 1) {
            System.err.println("Ожидается один аргумент: путь к конфигу. Справка: --help");
            System.exit(1);
        }
        try {
            var config = Config.load(Path.of(args.length == 0 ? "config.properties" : args[0]));
            Logging.setup();
            var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(config.timeoutSeconds())).build();
            var api = new VkApiClient(config, http);
            var users = new UserCollector(api).collect(config.minimumUsers());
            var result = new StatisticsService(api).collect(users);
            ConsoleReport.print(result.report());
            var file = Exporter.save(result, config.exportDirectory(), config.csv());
            System.out.println("\nJSON сохранён: " + file.toAbsolutePath());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Работа прервана");
            System.exit(1);
        } catch (IOException | IllegalArgumentException | VkException e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(1);
        }
    }
}
