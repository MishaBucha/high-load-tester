package org.bucha.high_load_tester;

import static org.bucha.high_load_tester.checker.RunnableChecker.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.bucha.high_load_tester.data.LoadTestReport;
import org.bucha.high_load_tester.data.RunnableTesting;
import org.junit.jupiter.api.Test;

class RunnableCheckerTest {

  @Test
  void run_rejectsNonPositiveHeapLimit() {
    RunnableTesting config =
        RunnableTesting.builder()
            .requestCount(1)
            .task(() -> {})
            .heapLimitMb(0L)
            .build();
    assertThrows(IllegalArgumentException.class, () -> run(config));
  }

  @Test
  void run_skipsTasksWhenHeapAlreadyOverLimit() {
    AtomicInteger executed = new AtomicInteger();
    RunnableTesting config =
        RunnableTesting.builder()
            .requestCount(100)
            .task(executed::incrementAndGet)
            .heapLimitMb(1L)
            .build();

    LoadTestReport report = run(config);

    assertEquals(1L, report.getHeapLimitMb());
    assertEquals(0, executed.get());
    assertEquals(0, report.getCompletedRequests());
    assertTrue(
        report.getErrors().stream()
            .anyMatch(msg -> msg.contains("Память исчерпана") && msg.contains("лимит 1 МБ")));
  }

  @Test
  void run_withHighHeapLimit_executesAllTasks() {
    AtomicInteger executed = new AtomicInteger();
    RunnableTesting config =
        RunnableTesting.builder()
            .requestCount(10)
            .task(executed::incrementAndGet)
            .heapLimitMb(Long.MAX_VALUE)
            .build();

    LoadTestReport report = run(config);

    assertEquals(Long.MAX_VALUE, report.getHeapLimitMb());
    assertEquals(10, executed.get());
    assertEquals(10, report.getCompletedRequests());
    assertTrue(report.getErrors().isEmpty());
  }
}
