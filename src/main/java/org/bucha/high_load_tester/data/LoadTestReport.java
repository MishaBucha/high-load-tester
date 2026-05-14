package org.bucha.high_load_tester.data;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Итог нагрузочного прогона: счётчики, длительность, пропускная способность, латентность, пики
 * CPU и heap, снимки метрик, ошибки и при необходимости копия лимита heap (поле heapLimitMb).
 */
@Builder
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class LoadTestReport {

  /** Запрошенное число выполнений задачи (как в конфигурации). */
  private long totalRequests;

  /** Фактически завершённых задач после блока finally исполнителя. */
  private long completedRequests;

  /** Длительность всего прогона по настенным часам, миллисекунды. */
  private long durationMs;

  /** Завершённые запросы в секунду (число завершённых / длительность в секундах). */
  private double throughput;

  /** Средняя латентность одной задачи, миллисекунды. */
  private double avgLatencyMs;

  /** Оценка 95-го персентиля латентности, миллисекунды. */
  private double p95LatencyMs;

  /** Оценка 99-го персентиля латентности, миллисекунды. */
  private double p99LatencyMs;

  /** Максимальная оценка загрузки CPU по снимкам метрик, в процентах. */
  private double peakCpuLoad;

  /** Максимальный зарегистрированный объём heap по снимкам, мегабайты. */
  private long peakMemoryMb;

  /** Временной ряд снимков метрик во время прогона (может быть пустым). */
  private List<MetricsSnapshot> snapshots;

  /** Краткие сообщения об ошибках (ожидание future, лимит памяти и т.п.). */
  private List<String> errors;

  /** Лимит heap (МБ), скопированный из конфигурации; если не задавали — null. */
  private Long heapLimitMb;

  /**
   * Человекочитаемый отчёт: ключевые числа, размер ряда снимков и число ошибок (без полного
   * вывода списков).
   */
  @Override
  public String toString() {

    return """
            
            ================= LOAD TEST REPORT =================
            
            Total requests: %d
            Completed requests: %d
            
            Total duration: %d ms
            Throughput: %.2f requests/sec
            
            ---------------- LATENCY ----------------
            
            Average latency: %.2f ms
            P95 latency: %.2f ms
            P99 latency: %.2f ms
            
            ---------------- RESOURCES ----------------
            
            Peak CPU usage: %.2f %%
            Peak heap memory usage: %d MB
            Heap limit (MB): %s
            
            ---------------- SNAPSHOTS ----------------
            
            Collected metrics snapshots: %d
            
            ---------------- ERRORS ----------------
            
            Errors count: %d
            
            ====================================================
            """
        .formatted(
            totalRequests,
            completedRequests,
            durationMs,
            throughput,
            avgLatencyMs,
            p95LatencyMs,
            p99LatencyMs,
            peakCpuLoad,
            peakMemoryMb,
            heapLimitMb != null ? heapLimitMb.toString() : "—",
            snapshots != null ? snapshots.size() : 0,
            errors != null ? errors.size() : 0
        );
  }
}
