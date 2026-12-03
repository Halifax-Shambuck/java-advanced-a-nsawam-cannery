package com.amalitech.cannery.stress;

import java.util.List;

/**
 * What a stress run found.
 *
 * @param settings the runs and threads used
 * @param wrongRuns runs whose totals differed from the expected answer, or that failed
 * @param crashedRuns runs in which a worker task failed
 * @param sampleFailures a description of the first few wrong runs
 * @param readersOpened shift-log readers opened over all runs
 * @param readersClosed shift-log readers closed over all runs
 */
public record StressOutcome(
    StressSettings settings,
    int wrongRuns,
    int crashedRuns,
    List<String> sampleFailures,
    int readersOpened,
    int readersClosed) {

  public StressOutcome {
    sampleFailures = List.copyOf(sampleFailures);
  }

  public int correctRuns() {
    return settings.runs() - wrongRuns;
  }
}
