package com.amalitech.cannery.tally;

import com.amalitech.cannery.io.ShiftLogDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** The nightly job: reads every shift log in parallel, one task per log, into one tally. */
public final class TallyJob {

  private final ShiftLogDirectory logDirectory;
  private final ShiftLogReader logReader;

  public TallyJob(ShiftLogDirectory logDirectory, ShiftLogReader logReader) {
    this.logDirectory = logDirectory;
    this.logReader = logReader;
  }

  /**
   * Tallies every log on the given number of threads.
   *
   * @throws TallyFailedException if any log could not be read; partial totals are never returned
   */
  public TallyResult tally(int threads) throws IOException, InterruptedException {
    ProductionTally tally = new ProductionTally();
    Map<Path, Future<?>> pendingLogs = submitEveryLog(tally, threads);
    for (Map.Entry<Path, Future<?>> pending : pendingLogs.entrySet()) {
      awaitLog(pending.getKey(), pending.getValue());
    }
    return tally.result();
  }

  private Map<Path, Future<?>> submitEveryLog(ProductionTally tally, int threads)
      throws IOException {
    Map<Path, Future<?>> pendingLogs = new LinkedHashMap<>();
    // close() shuts the pool down and waits for every task, on every exit path, with no timeout
    // that could expire unnoticed.
    try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
      for (Path log : logDirectory.listLogs()) {
        pendingLogs.put(log, pool.submit(() -> logReader.readInto(log, tally)));
      }
    }
    return pendingLogs;
  }

  // A log that failed must stop the night's report: partial totals printed as final were the
  // silent miscount the plant could not explain.
  private static void awaitLog(Path log, Future<?> result) throws InterruptedException {
    try {
      result.get();
    } catch (ExecutionException e) {
      throw new TallyFailedException("Failed to tally shift log " + log, e.getCause());
    }
  }
}
