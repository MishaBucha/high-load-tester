package org.bucha.high_load_tester.csv;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bucha.high_load_tester.data.LoadTestReport;
import org.bucha.high_load_tester.data.MetricsSnapshot;

/**
 * Запись отчёта нагрузочного теста в один UTF-8 CSV из трёх блоков (между блоками — пустая строка;
 * в Excel выглядит как несколько таблиц подряд).
 *
 * <p><b>Секция 1 — сводка</b>: колонки «Показатель», «Значение»; в первой колонке — русские
 * названия метрик (всего запросов, длительность, персентили и т.д.).
 *
 * <p><b>Секция 2 — снимки метрик</b>: время UTC, heap, CPU, активные и завершённые задачи.
 *
 * <p><b>Секция 3 — ошибки</b>: номер строки и текст сообщения.
 */
public final class CsvReportGenerator {

  public static final char SEPARATE_CSV = ',';

  private CsvReportGenerator() {
  }

  /**
   * Создаёт родительские каталоги для пути к файлу (если указаны) и перезаписывает файл отчётом.
   *
   * @param path   путь к файлу, например reports/run-1.csv
   * @param report результат прогона; null-поля в отчёте обрабатываются как пустые списки
   * @throws UncheckedIOException при ошибках записи или создания каталогов
   */
  public static void generateRunnableReport(String path, LoadTestReport report) {
    validateParam(path, report);

    Path file = Paths.get(System.getProperty("user.dir"))
        .resolve(path)
        .normalize();
    Path parent = file.getParent();

    try {
      if (parent != null) {
        Files.createDirectories(parent);
      }

      try (BufferedWriter w = Files.newBufferedWriter(
          file,
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE)) {

        writeSummarySection(w, report);
        w.newLine();

        writeSnapshotsSection(w, report.getSnapshots());
        w.newLine();

        writeErrorsSection(w, report.getErrors());
      }

    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void validateParam(String path, LoadTestReport report) {
    Objects.requireNonNull(path, "path");

    if (path.isBlank()) {
      throw new IllegalArgumentException("path must not be blank");
    }

    Objects.requireNonNull(report, "report");
  }

  private static void writeSummarySection(BufferedWriter w, LoadTestReport r) throws IOException {
    w.write(escapeCsv("Показатель"));
    w.write(',');
    w.write(escapeCsv("Значение"));
    w.newLine();
    writePair(w, "Всего запросов (план)", Long.toString(r.getTotalRequests()));
    writePair(w, "Выполнено запросов", Long.toString(r.getCompletedRequests()));
    writePair(w, "Длительность прогона (мс)", Long.toString(r.getDurationMs()));
    writePair(w, "Пропускная способность (запросов/с)", formatDouble(r.getThroughput()));
    writePair(w, "Средняя латентность (мс)", formatDouble(r.getAvgLatencyMs()));
    writePair(w, "Латентность P95 (мс)", formatDouble(r.getP95LatencyMs()));
    writePair(w, "Латентность P99 (мс)", formatDouble(r.getP99LatencyMs()));
    writePair(w, "Пик загрузки CPU (%)", formatDouble(r.getPeakCpuLoad()));
    writePair(w, "Пик памяти heap (МБ)", Long.toString(r.getPeakMemoryMb()));
    List<MetricsSnapshot> snapshots = r.getSnapshots();
    writePair(w, "Количество снимков метрик",
        Integer.toString(snapshots == null ? 0 : snapshots.size()));
    List<String> errors = r.getErrors();
    writePair(w, "Количество ошибок", Integer.toString(errors == null ? 0 : errors.size()));
    if (r.getHeapLimitMb() != null) {
      writePair(w, "Лимит heap (МБ)", Long.toString(r.getHeapLimitMb()));
    } else {
      writePair(w, "Лимит heap (МБ)", "не задан");
    }
  }

  private static void writePair(BufferedWriter w, String name, String value) throws IOException {
    w.write(escapeCsv(name));
    w.write(',');
    w.write(escapeCsv(value));
    w.newLine();
  }

  private static void writeSnapshotsSection(BufferedWriter w, List<MetricsSnapshot> snapshots)
      throws IOException {
    w.write(escapeCsv("Время снимка (UTC)"));
    w.write(',');
    w.write(escapeCsv("Память heap (МБ)"));
    w.write(',');
    w.write(escapeCsv("Загрузка CPU (%)"));
    w.write(',');
    w.write(escapeCsv("Активных задач нагрузки"));
    w.write(',');
    w.write(escapeCsv("Выполнено задач к моменту снимка"));
    w.newLine();
    if (snapshots == null || snapshots.isEmpty()) {
      return;
    }
    for (MetricsSnapshot s : snapshots) {
      w.write(escapeCsv(s.getTimestamp() == null ? "" : s.getTimestamp().toString()));
      w.write(',');
      w.write(Long.toString(s.getUsedMemoryMb()));
      w.write(',');
      w.write(formatDouble(s.getCpuLoad()));
      w.write(',');
      w.write(Integer.toString(s.getActiveThreads()));
      w.write(',');
      w.write(Long.toString(s.getCompletedTasks()));
      w.newLine();
    }
  }

  private static void writeErrorsSection(BufferedWriter w, List<String> errors) throws IOException {
    w.write(escapeCsv("Номер"));
    w.write(',');
    w.write(escapeCsv("Текст ошибки"));
    w.newLine();
    if (errors == null || errors.isEmpty()) {
      return;
    }
    for (int i = 0; i < errors.size(); i++) {
      w.write(Integer.toString(i));
      w.write(SEPARATE_CSV);
      w.write(escapeCsv(errors.get(i) == null ? "" : errors.get(i)));
      w.newLine();
    }
  }

  private static String formatDouble(double v) {
    return String.format(Locale.US, "%.6f", v);
  }

  /**
   * Экранирование поля для CSV (RFC 4180): кавычки удваиваются, при необходимости поле в двойных
   * кавычках.
   */
  public static String escapeCsv(String value) {
    boolean needQuotes =
        value.indexOf(',') >= 0
            || value.indexOf('"') >= 0
            || value.indexOf('\n') >= 0
            || value.indexOf('\r') >= 0;
    String body = value.replace("\"", "\"\"");
    if (needQuotes) {
      return '"' + body + '"';
    }
    return body;
  }
}
