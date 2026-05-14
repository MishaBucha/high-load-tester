package org.bucha.high_load_tester;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.bucha.high_load_tester.csv.CsvReportGenerator;
import org.bucha.high_load_tester.data.LoadTestReport;
import org.bucha.high_load_tester.data.MetricsSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvReportGeneratorTest {

  @Test
  void generateRunnableReport_rejectsBlankPath() {
    LoadTestReport report = LoadTestReport.builder().build();
    assertThrows(IllegalArgumentException.class, () -> CsvReportGenerator.generateRunnableReport("  ", report));
  }

  @Test
  void escapeCsv_quotesCommasAndQuotes() {
    assertEquals("a", CsvReportGenerator.escapeCsv("a"));
    assertEquals("\"a,b\"", CsvReportGenerator.escapeCsv("a,b"));
    assertEquals("\"a\"\"b\"", CsvReportGenerator.escapeCsv("a\"b"));
  }

  @Test
  void generateRunnableReport_createsFileAndNestedDirs(@TempDir Path tmp) throws Exception {
    Path out = tmp.resolve("nested").resolve("out.csv");
    LoadTestReport report =
        LoadTestReport.builder()
            .totalRequests(2)
            .completedRequests(2)
            .durationMs(100)
            .throughput(20.0)
            .avgLatencyMs(1.5)
            .p95LatencyMs(2.0)
            .p99LatencyMs(3.0)
            .peakCpuLoad(50.0)
            .peakMemoryMb(128)
            .snapshots(
                List.of(
                    MetricsSnapshot.builder()
                        .timestamp(Instant.parse("2026-01-01T12:00:00Z"))
                        .usedMemoryMb(64)
                        .cpuLoad(25.5)
                        .activeThreads(2)
                        .completedTasks(1)
                        .build()))
            .errors(List.of("plain", "with,comma"))
            .heapLimitMb(128L)
            .build();

    CsvReportGenerator.generateRunnableReport(out.toString(), report);

    assertTrue(Files.isRegularFile(out));
    String text = Files.readString(out, StandardCharsets.UTF_8);
    assertTrue(text.contains("Показатель,Значение"));
    assertTrue(text.contains("Всего запросов (план),2"));
    assertTrue(text.contains("Время снимка (UTC)"));
    assertTrue(text.contains("2026-01-01T12:00:00Z"));
    assertTrue(text.contains("Текст ошибки"));
    assertTrue(text.contains("\"with,comma\""));
    assertTrue(text.contains("Лимит heap (МБ),128"));
  }
}
