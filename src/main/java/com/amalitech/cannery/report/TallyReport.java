package com.amalitech.cannery.report;

import com.amalitech.cannery.tally.TallyResult;
import java.io.PrintStream;
import java.util.TreeMap;

/** Prints the morning report, in exactly the format the plant has always received. */
public final class TallyReport {

  private final PrintStream out;

  public TallyReport(PrintStream out) {
    this.out = out;
  }

  public void print(TallyResult result) {
    out.println("Shippable cases per line:");
    new TreeMap<>(result.shippableByLine())
        .forEach((lineId, cases) -> out.println("  " + lineId + ": " + cases));
    out.println(
        "Held cases: " + result.heldCases() + " (" + result.heldRunCount() + " held runs)");
    out.println("Grand shippable total: " + result.grandShippableTotal());
  }
}
