package org.bucha.high_load_tester;

import static org.bucha.high_load_tester.checker.RunnableChecker.run;

import java.nio.file.Path;
import java.time.Duration;
import org.bucha.high_load_tester.csv.CsvReportGenerator;
import org.bucha.high_load_tester.data.LoadTestReport;
import org.bucha.high_load_tester.data.RunnableTesting;

/**
 * Точка входа: запуск нагрузочного теста (sleep), вывод отчёта в консоль и запись CSV в каталог
 * test/ относительно рабочей директории процесса (из корня проекта — test/load-test-report.csv).
 * Путь, начинающийся с /test, указывает на корень файловой системы и часто даёт ошибку только для чтения.
 */
public class Main {

  /** Относительный путь к CSV (от рабочей директории процесса). */
  public static final Path DEFAULT_CSV_REPORT = Path.of("test", "load-test-report.csv");

  /**
   * @param args аргументы командной строки (не используются)
   */
  public static void main(String[] args) {
    LoadTestReport report = run(
        RunnableTesting.builder()
            .requestCount(1000_000)
            .heapLimitMb(500L)
            .task(() -> {
              try {
                Thread.sleep(Duration.ofMillis(10));
              } catch (InterruptedException e) {
                throw new RuntimeException(e);
              }
            })
            .build()
    );
    CsvReportGenerator.generateRunnableReport(DEFAULT_CSV_REPORT.toString(), report);
    System.out.println(report);
    System.out.println(report.getErrors());
  }
}
