package com.amalitech.cannery.stress;

import com.amalitech.cannery.tally.TallyResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The known correct answer for the sample data, stored as {@code grand,held,heldRuns} in
 * {@code EXPECTED.txt}. Reading and writing both live here so the file format has one owner.
 */
public record ExpectedTotals(long grandShippable, long heldCases, int heldRuns) {

  public static final String FILE_NAME = "EXPECTED.txt";

  private static final String SEPARATOR = ",";
  private static final int GRAND_SHIPPABLE_FIELD = 0;
  private static final int HELD_CASES_FIELD = 1;
  private static final int HELD_RUNS_FIELD = 2;

  public static ExpectedTotals read(Path file) throws IOException {
    String[] fields = Files.readString(file).trim().split(SEPARATOR);
    return new ExpectedTotals(
        Long.parseLong(fields[GRAND_SHIPPABLE_FIELD]),
        Long.parseLong(fields[HELD_CASES_FIELD]),
        Integer.parseInt(fields[HELD_RUNS_FIELD]));
  }

  public void write(Path file) throws IOException {
    Files.writeString(
        file, grandShippable + SEPARATOR + heldCases + SEPARATOR + heldRuns + "\n");
  }

  public boolean matches(TallyResult result) {
    return result.grandShippableTotal() == grandShippable
        && result.heldCases() == heldCases
        && result.heldRunCount() == heldRuns;
  }
}
