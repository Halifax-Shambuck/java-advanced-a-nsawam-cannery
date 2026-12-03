package com.nsawam.cannery.cli;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Nsawam Cannery nightly production tally: reads the day's shift logs and reports the shippable
 * cases per production line, with quality-hold cases counted apart. See {@link TallyCommands} for
 * the commands and exit codes.
 */
public final class BatchTally {

  private static final Path DATA_DIRECTORY = Path.of("data");

  private BatchTally() {}

  // Kept to this one line because System.exit would end a test's JVM, so it cannot be tested;
  // everything it calls is tested through TallyCommands.
  public static void main(String[] args) throws IOException, InterruptedException {
    System.exit(new TallyCommands(DATA_DIRECTORY, System.out).execute(args));
  }
}
