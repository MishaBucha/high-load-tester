# high-load-tester

Небольшая Java-библиотека для **нагрузочного прогона** переданного `Runnable` заданное число раз с замером латентности, CPU, heap и выгрузкой отчёта в CSV.

**Группа / артефакт:** `org.bucha` / `high-load-tester` (см. `build.gradle`, публикация Maven).

## Требования

- **JDK 21+** (используются виртуальные потоки `Executors.newVirtualThreadPerTaskExecutor()`).
- **Gradle** (обёртка `gradlew` в репозитории).

В `settings.gradle` подключены корпоративные Maven-репозитории; для сборки из вашей среды должны быть заданы свойства Gradle (учётные данные и URL репозиториев), либо замените блок репозиториев на публичные зеркала.

## Сборка и тесты

```bash
./gradlew compileJava
./gradlew test
./gradlew jar
```

## Основное API

Точка входа прогона — статический метод **`RunnableChecker.run`** (`org.bucha.high_load_tester.checker`):

```java
import static org.bucha.high_load_tester.checker.RunnableChecker.run;

LoadTestReport report = run(
    RunnableTesting.builder()
        .requestCount(100_000)
        .task(() -> { /* нагрузка */ })
        .heapLimitMb(512L)   // опционально: лимит используемого heap (МБ)
        .build()
);
```

### Поведение

- Все задачи ставятся в очередь **сразу** (burst по параллелизму), не модель «фиксированный RPS».
- Каждые **100 мс** снимаются метрики процесса (heap, оценка загрузки CPU, число активных и завершённых задач).
- В отчёте: длительность, throughput, средняя латентность, P95/P99, пики CPU и heap, список снимков, ошибки.
- **`heapLimitMb`**: если задано значение `> 0` и используемый heap (МБ) **не ниже** лимита, пользовательская задача **не выполняется**; в `errors` один раз добавляется сообщение о исчерпании памяти. Значение `null` — проверка отключена. Некорректный порог (`≤ 0` при не-`null`) даёт `IllegalArgumentException` при старте `run`.

Используется **Sun/Oracle** `com.sun.management.OperatingSystemMXBean` для времени CPU процесса — учитывайте при переносе на нестандартные JDK.

## CSV

`CsvReportGenerator.generateRunnableReport(path, report)` — UTF-8 CSV с тремя блоками (сводка, снимки метрик, ошибки), каталог по пути создаётся при необходимости.

## Пример приложения

Класс **`Main`** запускает демо-прогон, печатает `LoadTestReport` и пишет CSV в **`test/load-test-report.csv`** относительно текущей рабочей директории (не используйте абсолютный путь вида `/test/...` на Unix — это корень ФС).

Проще всего запускать **`Main`** из IDE с рабочей директорией в корне репозитория. Тонкий JAR из `./gradlew jar` не содержит транзитивных зависимостей Gradle — для CLI-запуска добавьте задачу `JavaExec` / плагин `application` или подключайте артефакт как зависимость в другом проекте.

## Структура исходников

| Пакет / класс | Назначение |
|---------------|------------|
| `checker.RunnableChecker` | Прогон нагрузки и построение отчёта |
| `data.RunnableTesting` | Конфигурация: `task`, `requestCount`, `heapLimitMb` |
| `data.LoadTestReport` | Итог прогона |
| `data.MetricsSnapshot` | Один срез метрик по времени |
| `csv.CsvReportGenerator` | Запись отчёта в CSV |
