package org.bucha.high_load_tester.checker;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.bucha.high_load_tester.data.LoadTestReport;
import org.bucha.high_load_tester.data.MetricsSnapshot;
import org.bucha.high_load_tester.data.RunnableTesting;

/**
 * Запускает нагрузочный прогон: заданное число раз выполняет переданный Runnable на виртуальных
 * потоках (все задачи ставятся в очередь сразу — burst, не фиксированный RPS).
 *
 * <p>Каждые 100 мс снимаются метрики: загрузка CPU (по приросту времени CPU процесса),
 * используемый
 * heap, число активных и завершённых задач. По итогам строится отчёт с латентностью, персентилями и
 * пиками. Если задан лимит heap (МБ) и используемая память не ниже лимита, задачи не выполняются, в
 * отчёт добавляется одна ошибка «Память исчерпана».
 */
public class RunnableChecker {

  /**
   * Полный цикл нагрузочного теста по переданной конфигурации.
   *
   * @param config число запросов, задача и опциональный лимит heap
   * @return отчёт; список ошибок заполняется при сбое ожидания future и при срабатывании лимита
   * heap
   */
  public static LoadTestReport run(RunnableTesting config) {
    Long heapLimitMb = config.getHeapLimitMb();
    if (heapLimitMb != null && heapLimitMb <= 0) {
      throw new IllegalArgumentException("heapLimitMb must be null or > 0, got: " + heapLimitMb);
    }

    OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();

    List<MetricsSnapshot> snapshots = Collections.synchronizedList(new ArrayList<>());
    List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
    List<String> errors = Collections.synchronizedList(new ArrayList<>());

    AtomicLong completedTasks = new AtomicLong();
    AtomicInteger activeVirtualThreads = new AtomicInteger();
    AtomicBoolean memoryLimitMessageLogged = new AtomicBoolean();

    ScheduledExecutorService metricsExecutor = Executors.newSingleThreadScheduledExecutor();

    long startedAt = System.currentTimeMillis();

    AtomicLong prevCpuTime = new AtomicLong(osBean.getProcessCpuTime());
    AtomicLong prevTime = new AtomicLong(System.nanoTime());
    int cores = Runtime.getRuntime().availableProcessors();

    metricsExecutor.scheduleAtFixedRate(() -> {
      long usedMemoryMb = getUsedMemoryMb(memoryBean);
      long currentCpuTime = osBean.getProcessCpuTime();
      long currentTime = System.nanoTime();
      long cpuTimeDelta = currentCpuTime - prevCpuTime.get();
      long timeDelta = currentTime - prevTime.get();
      double cpuLoad = (timeDelta == 0)
          ? 0
          : (cpuTimeDelta / (double) timeDelta) / cores * 100.0;

      prevCpuTime.set(currentCpuTime);
      prevTime.set(currentTime);

      snapshots.add(buildMetric(
          usedMemoryMb,
          cpuLoad,
          activeVirtualThreads,
          completedTasks
      ));

    }, 0, 100, TimeUnit.MILLISECONDS);

    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {

      List<? extends Future<?>> futures = IntStream
          .range(0, config.getRequestCount())
          .mapToObj(i -> executor.submit(() -> {
            createTask(
                config,
                memoryBean,
                activeVirtualThreads,
                latencies,
                completedTasks,
                memoryLimitMessageLogged,
                errors);
          }))
          .toList();

      for (Future<?> future : futures) {
        try {
          future.get();
        } catch (Exception e) {
          errors.add(e.getMessage());
        }
      }
    } finally {
      metricsExecutor.shutdown();
    }

    long finishedAt = System.currentTimeMillis();
    long durationMs = finishedAt - startedAt;

    List<Long> sortedLatencies = latencies.stream()
        .sorted()
        .toList();

    double avgLatencyMs = calculatesAvgLatencyMs(latencies);
    double p95LatencyMs = calculatePNLatencyMs(sortedLatencies, 0.95);
    double p99LatencyMs = calculatePNLatencyMs(sortedLatencies, 0.99);
    long peakMemory = getPeakMemory(snapshots);
    double peakCpu = getPeakCpu(snapshots);
    double throughput = getThroughput(completedTasks, durationMs);

    return LoadTestReport.builder()
        .totalRequests(config.getRequestCount())
        .completedRequests(completedTasks.get())
        .durationMs(durationMs)
        .throughput(throughput)
        .avgLatencyMs(avgLatencyMs)
        .p95LatencyMs(p95LatencyMs)
        .p99LatencyMs(p99LatencyMs)
        .peakCpuLoad(peakCpu)
        .peakMemoryMb(peakMemory)
        .snapshots(snapshots)
        .errors(errors)
        .heapLimitMb(heapLimitMb)
        .build();
  }

  /**
   * Одна единица нагрузки: при заданном лимите heap и использованной памяти не ниже лимита задача
   * не выполняется, в список ошибок один раз добавляется сообщение; иначе счётчик активных,
   * выполнение задачи, в finally — латентность и счётчик завершённых.
   */
  private static void createTask(
      RunnableTesting config,
      MemoryMXBean memoryBean,
      AtomicInteger activeVirtualThreads,
      List<Long> latencies,
      AtomicLong completedTasks,
      AtomicBoolean memoryLimitMessageLogged,
      List<String> errors) {
    Long limitMb = config.getHeapLimitMb();
    if (limitMb != null) {
      long usedMb = getUsedMemoryMb(memoryBean);
      if (usedMb >= limitMb) {
        if (memoryLimitMessageLogged.compareAndSet(false, true)) {
          errors.add(
              "Память исчерпана: использовано heap %d МБ, задан лимит %d МБ"
                  .formatted(usedMb, limitMb));
        }
        return;
      }
    }

    activeVirtualThreads.incrementAndGet();
    long start = System.nanoTime();
    try {
      config.getTask().run();
    } finally {
      long latency = System.nanoTime() - start;
      latencies.add(latency);
      completedTasks.incrementAndGet();
      activeVirtualThreads.decrementAndGet();
    }
  }

  /**
   * Собирает один срез метрик для списка снимков.
   */
  private static MetricsSnapshot buildMetric(long usedMemoryMb, double cpuLoad,
      AtomicInteger activeVirtualThreads, AtomicLong completedTasks) {
    return MetricsSnapshot.builder()
        .timestamp(Instant.now())
        .usedMemoryMb(usedMemoryMb)
        .cpuLoad(cpuLoad)
        .activeThreads(activeVirtualThreads.get())
        .completedTasks(completedTasks.get())
        .build();
  }

  /**
   * Текущий использованный heap процесса, в мегабайтах (целочисленное деление на 1024²).
   */
  private static long getUsedMemoryMb(MemoryMXBean memoryBean) {
    return memoryBean.getHeapMemoryUsage().getUsed()
        / 1024 / 1024;
  }

  /**
   * Пропускная способность: завершённые задачи за секунду по фактической длительности прогона (wall
   * clock).
   */
  private static double getThroughput(AtomicLong completedTasks, long durationMs) {
    return completedTasks.get()
        / (durationMs / 1000.0);
  }

  /**
   * Максимальная загрузка CPU среди снимков; при пустом списке — 0.
   */
  private static double getPeakCpu(List<MetricsSnapshot> snapshots) {
    return snapshots.stream()
        .mapToDouble(MetricsSnapshot::getCpuLoad)
        .max()
        .orElse(0);
  }

  /**
   * Максимальный объём heap среди снимков; при пустом списке — 0.
   */
  private static long getPeakMemory(List<MetricsSnapshot> snapshots) {
    return snapshots.stream()
        .mapToLong(MetricsSnapshot::getUsedMemoryMb)
        .max()
        .orElse(0);
  }

  /**
   * Персентиль латентности по отсортированному списку (наносекунды), результат в миллисекундах.
   * Индекс: ceil(p * n) - 1, зажатый в диапазон от 0 до n - 1.
   *
   * @param sortedLatencies наносекунды, по возрастанию
   * @param p               доля от 0 до 1 (например 0.95 для P95)
   */
  private static double calculatePNLatencyMs(List<Long> sortedLatencies, double p) {
    if (sortedLatencies.isEmpty()) {
      return 0;
    }

    int index = (int) Math.ceil(p * sortedLatencies.size()) - 1;
    index = Math.max(0, Math.min(index, sortedLatencies.size() - 1));

    return sortedLatencies.get(index) / 1_000_000.0;
  }

  /**
   * Средняя латентность в миллисекундах; вход — наносекунды на задачу.
   */
  private static double calculatesAvgLatencyMs(List<Long> latencies) {
    return latencies.stream()
        .mapToLong(Long::longValue)
        .average()
        .orElse(0) / 1_000_000.0;
  }
}
