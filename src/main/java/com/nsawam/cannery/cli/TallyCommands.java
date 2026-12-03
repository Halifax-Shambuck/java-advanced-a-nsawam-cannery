package com.nsawam.cannery.cli;

import com.nsawam.cannery.io.ShiftLogDirectory;
import com.nsawam.cannery.io.TrackedLogOpener;
import com.nsawam.cannery.parsing.ShiftLogFormat;
import com.nsawam.cannery.report.StressReport;
import com.nsawam.cannery.report.TallyReport;
import com.nsawam.cannery.samples.SampleLogGenerator;
import com.nsawam.cannery.stress.ExpectedTotals;
import com.nsawam.cannery.stress.StressHarness;
import com.nsawam.cannery.stress.StressSettings;
import com.nsawam.cannery.tally.ShiftLogReader;
import com.nsawam.cannery.tally.TallyJob;
import com.nsawam.cannery.tally.TallyResult;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;

/**
 * The commands the job offers: {@code run} (the default), {@code stress [runs] [threads]} and
 * {@code generate}. This is the one place that creates and wires the parts together.
 */
public final class TallyCommands {

  static final int EXIT_CLEAN = 0;
  static final int EXIT_RECORDS_EXCLUDED = 2;

  private static final String RUN = "run";
  private static final String STRESS = "stress";
  private static final String GENERATE = "generate";
  private static final int RUN_THREADS = 8;
  private static final int DEFAULT_STRESS_RUNS = 200;
  private static final int DEFAULT_STRESS_THREADS = 16;
  private static final int COMMAND_ARGUMENT = 0;
  private static final int RUNS_ARGUMENT = 1;
  private static final int THREADS_ARGUMENT = 2;

  private final Path dataDirectory;
  private final PrintStream out;

  public TallyCommands(Path dataDirectory, PrintStream out) {
    this.dataDirectory = dataDirectory;
    this.out = out;
  }

  /** Runs the command named in {@code args} and returns the exit code for the process. */
  public int execute(String[] args) throws IOException, InterruptedException {
    String command = args.length > COMMAND_ARGUMENT ? args[COMMAND_ARGUMENT] : RUN;
    return switch (command) {
      case GENERATE -> generate();
      case STRESS -> stress(stressSettings(args));
      default -> run();
    };
  }

  // A non-zero exit lets the scheduler that runs the night job flag the morning that the totals
  // are incomplete, even if nobody reads the banner.
  private int run() throws IOException, InterruptedException {
    TallyResult result = newTallyJob(new TrackedLogOpener()).tally(RUN_THREADS);
    new TallyReport(out).print(result);
    return result.reconciliation().isClean() ? EXIT_CLEAN : EXIT_RECORDS_EXCLUDED;
  }

  private int stress(StressSettings settings) throws IOException, InterruptedException {
    TrackedLogOpener logOpener = new TrackedLogOpener();
    ExpectedTotals expected = ExpectedTotals.read(dataDirectory.resolve(ExpectedTotals.FILE_NAME));
    StressHarness harness = new StressHarness(newTallyJob(logOpener), logOpener, expected);
    new StressReport(out).print(harness.run(settings));
    return EXIT_CLEAN;
  }

  private int generate() throws IOException {
    SampleLogGenerator generator = new SampleLogGenerator(dataDirectory, new ShiftLogFormat());
    ExpectedTotals expected = generator.generate();
    out.println("Generated " + SampleLogGenerator.LOG_COUNT + " files. Expected: "
        + "grand total " + expected.grandShippable() + ", held cases " + expected.heldCases()
        + ", " + expected.heldRuns() + " held-run notes.");
    return EXIT_CLEAN;
  }

  private TallyJob newTallyJob(TrackedLogOpener logOpener) {
    ShiftLogReader logReader = new ShiftLogReader(logOpener, new ShiftLogFormat());
    return new TallyJob(new ShiftLogDirectory(dataDirectory), logReader);
  }

  private static StressSettings stressSettings(String[] args) {
    return new StressSettings(
        intArgument(args, RUNS_ARGUMENT, DEFAULT_STRESS_RUNS),
        intArgument(args, THREADS_ARGUMENT, DEFAULT_STRESS_THREADS));
  }

  private static int intArgument(String[] args, int position, int fallback) {
    return args.length > position ? Integer.parseInt(args[position]) : fallback;
  }
}
