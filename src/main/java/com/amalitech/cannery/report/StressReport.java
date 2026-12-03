package com.amalitech.cannery.report;

import com.amalitech.cannery.stress.StressOutcome;
import java.io.PrintStream;

/** Prints a stress outcome in the format the original harness used, so old and new compare. */
public final class StressReport {

  private final PrintStream out;

  public StressReport(PrintStream out) {
    this.out = out;
  }

  public void print(StressOutcome outcome) {
    outcome.sampleFailures().forEach(out::println);
    out.println("--- " + outcome.settings().runs() + " runs on " + outcome.settings().threads()
        + " threads: " + outcome.wrongRuns() + " wrong, " + outcome.crashedRuns()
        + " with a crashed worker, " + outcome.correctRuns() + " correct");
    out.println("--- log readers opened: " + outcome.readersOpened()
        + ", closed: " + outcome.readersClosed());
  }
}
