package org.bucha.high_load_tester.data;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Один срез состояния JVM/процесса в момент опроса (планировщик метрик в RunnableChecker).
 */
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class MetricsSnapshot {

  /** Время фиксации среза. */
  private Instant timestamp;

  /** Использованный heap, мегабайты. */
  private long usedMemoryMb;

  /**
   * Оценка загрузки CPU процесса относительно доступных ядер, в процентах.
   */
  private double cpuLoad;

  /** Сколько задач нагрузки сейчас выполняется (внутри вызова task). */
  private int activeThreads;

  /** Сколько задач уже завершено на момент среза. */
  private long completedTasks;
}
