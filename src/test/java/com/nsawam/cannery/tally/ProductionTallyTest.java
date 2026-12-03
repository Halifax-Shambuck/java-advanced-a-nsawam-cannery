package com.nsawam.cannery.tally;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nsawam.cannery.domain.ProductionRun;
import com.nsawam.cannery.domain.QualityHoldRun;
import com.nsawam.cannery.domain.StandardRun;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class ProductionTallyTest {

  private static final int THREADS = 16;
  private static final int RUNS_PER_THREAD = 2_000;
  private static final int PRODUCTION_LINES = 3;
  private static final int HOLD_EVERY_NTH_RUN = 10;
  private static final long STANDARD_CASES_PER_RUN = 1;
  private static final long HELD_CASES_PER_RUN = 2;

  private final ProductionTally tally = new ProductionTally();

  @Test
  void standardRunAddsToItsLineOnly() {
    tally.record(new StandardRun("LINE_A", "R1", 70));
    tally.record(new StandardRun("LINE_A", "R2", 30));
    tally.record(new StandardRun("LINE_B", "R3", 5));

    TallyResult result = tally.result();

    assertAll(
        () -> assertEquals(Map.of("LINE_A", 100L, "LINE_B", 5L), result.shippableByLine()),
        () -> assertEquals(0, result.heldCases()),
        () -> assertEquals(0, result.heldRunCount()));
  }

  @Test
  void qualityHoldRunIsCountedApartAndNoted() {
    tally.record(new QualityHoldRun("LINE_A", "R1", 40));

    TallyResult result = tally.result();

    assertAll(
        () -> assertEquals(Map.of(), result.shippableByLine()),
        () -> assertEquals(40, result.heldCases()),
        () -> assertEquals(Set.of("Held: 40 cases on LINE_A, run R1"), result.holdNotes()));
  }

  // Many threads record into the same three lines at once, so any update that is not atomic loses
  // counts. A race shows only on an unlucky interleaving, which is why the test repeats.
  @RepeatedTest(20)
  void concurrentRecordingLosesNothing() throws Exception {
    CountDownLatch startTogether = new CountDownLatch(1);
    List<Future<?>> workers = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
      for (int thread = 0; thread < THREADS; thread++) {
        int threadId = thread;
        workers.add(pool.submit(() -> recordBatch(threadId, startTogether)));
      }
      startTogether.countDown();
    }
    for (Future<?> worker : workers) {
      worker.get();
    }
    assertExactTotals(tally.result());
  }

  private void recordBatch(int threadId, CountDownLatch startTogether) {
    awaitStart(startTogether);
    for (int runIndex = 0; runIndex < RUNS_PER_THREAD; runIndex++) {
      tally.record(runFor(threadId, runIndex));
    }
  }

  private static ProductionRun runFor(int threadId, int runIndex) {
    String lineId = "LINE_" + (char) ('A' + runIndex % PRODUCTION_LINES);
    String runId = threadId + "-" + runIndex;
    return runIndex % HOLD_EVERY_NTH_RUN == 0
        ? new QualityHoldRun(lineId, runId, HELD_CASES_PER_RUN)
        : new StandardRun(lineId, runId, STANDARD_CASES_PER_RUN);
  }

  private static void awaitStart(CountDownLatch startTogether) {
    try {
      startTogether.await();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted before start", e);
    }
  }

  private static void assertExactTotals(TallyResult result) {
    int heldPerThread = RUNS_PER_THREAD / HOLD_EVERY_NTH_RUN;
    int standardPerThread = RUNS_PER_THREAD - heldPerThread;
    assertAll(
        () -> assertEquals(
            THREADS * standardPerThread * STANDARD_CASES_PER_RUN, result.grandShippableTotal()),
        () -> assertEquals(THREADS * heldPerThread * HELD_CASES_PER_RUN, result.heldCases()),
        () -> assertEquals(THREADS * heldPerThread, result.heldRunCount()),
        () -> assertEquals(
            (long) THREADS * standardPerThread, result.reconciliation().standardRecords()),
        () -> assertEquals((long) THREADS * heldPerThread, result.reconciliation().heldRecords()));
  }
}
