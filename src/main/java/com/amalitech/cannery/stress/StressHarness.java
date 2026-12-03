package com.amalitech.cannery.stress;

import com.amalitech.cannery.io.TrackedLogOpener;
import com.amalitech.cannery.tally.TallyFailedException;
import com.amalitech.cannery.tally.TallyJob;
import com.amalitech.cannery.tally.TallyResult;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs the whole job many times and compares every result with the known answer. One correct run
 * proves nothing about a race; hundreds of runs under real concurrency do.
 */
public final class StressHarness {

  private static final int MAX_SAMPLE_FAILURES = 10;

  private final TallyJob job;
  private final TrackedLogOpener logOpener;
  private final ExpectedTotals expected;

  public StressHarness(TallyJob job, TrackedLogOpener logOpener, ExpectedTotals expected) {
    this.job = job;
    this.logOpener = logOpener;
    this.expected = expected;
  }

  public StressOutcome run(StressSettings settings) throws IOException, InterruptedException {
    int wrongRuns = 0;
    int crashedRuns = 0;
    List<String> sampleFailures = new ArrayList<>();
    for (int runNumber = 0; runNumber < settings.runs(); runNumber++) {
      RunCheck check = checkOneRun(runNumber, settings.threads());
      if (check.crashed()) {
        crashedRuns++;
      }
      if (!check.correct()) {
        wrongRuns++;
        if (sampleFailures.size() < MAX_SAMPLE_FAILURES) {
          sampleFailures.add(check.description());
        }
      }
    }
    return new StressOutcome(settings, wrongRuns, crashedRuns, sampleFailures,
        logOpener.openedCount(), logOpener.closedCount());
  }

  private RunCheck checkOneRun(int runNumber, int threads)
      throws IOException, InterruptedException {
    try {
      TallyResult result = job.tally(threads);
      boolean correct = expected.matches(result) && result.reconciliation().isClean();
      return new RunCheck(correct, false, describe(runNumber, result));
    } catch (TallyFailedException failure) {
      String description = "run " + runNumber + ": a worker task failed: " + failure.getMessage()
          + ": " + failure.getCause();
      return new RunCheck(false, true, description);
    }
  }

  private String describe(int runNumber, TallyResult result) {
    return "run " + runNumber
        + ": grand " + result.grandShippableTotal() + " (expected " + expected.grandShippable()
        + "), held cases " + result.heldCases() + " (expected " + expected.heldCases()
        + "), held-run notes " + result.heldRunCount() + " (expected " + expected.heldRuns()
        + "), rejected records " + result.reconciliation().rejectedCount();
  }

  private record RunCheck(boolean correct, boolean crashed, String description) {}
}
