package com.amalitech.cannery.report;

import com.amalitech.cannery.tally.Reconciliation;
import com.amalitech.cannery.tally.TallyResult;
import java.io.PrintStream;
import java.util.TreeMap;

/**
 * Prints the morning report: the totals in exactly the format the plant has always received, then
 * a reconciliation showing that every record read was counted.
 */
public final class TallyReport {

  private static final int MAX_LISTED_REJECTIONS = 20;

  private final PrintStream out;

  public TallyReport(PrintStream out) {
    this.out = out;
  }

  public void print(TallyResult result) {
    printFailureBanner(result.reconciliation());
    printTotals(result);
    printReconciliation(result.reconciliation());
  }

  // The banner comes first so nobody can read the totals without seeing that they are incomplete.
  private void printFailureBanner(Reconciliation reconciliation) {
    if (reconciliation.rejectedCount() > 0) {
      out.println("RECONCILIATION FAILED: " + reconciliation.rejectedCount()
          + " records excluded from the totals below");
    }
    if (!reconciliation.reconciles()) {
      out.println("RECONCILIATION FAILED: " + reconciliation.recordsRead() + " records read but "
          + reconciliation.recordsAccountedFor() + " accounted for");
    }
  }

  private void printTotals(TallyResult result) {
    out.println("Shippable cases per line:");
    new TreeMap<>(result.shippableByLine())
        .forEach((lineId, cases) -> out.println("  " + lineId + ": " + cases));
    out.println(
        "Held cases: " + result.heldCases() + " (" + result.heldRunCount() + " held runs)");
    out.println("Grand shippable total: " + result.grandShippableTotal());
  }

  private void printReconciliation(Reconciliation reconciliation) {
    out.println("Reconciliation: " + reconciliation.recordsRead() + " records read = "
        + reconciliation.standardRecords() + " standard + " + reconciliation.heldRecords()
        + " quality-hold + " + reconciliation.rejectedCount() + " rejected");
    if (reconciliation.isClean()) {
      out.println("All records accounted for.");
    } else {
      printRejections(reconciliation);
    }
  }

  private void printRejections(Reconciliation reconciliation) {
    reconciliation.rejectedRecords().stream()
        .limit(MAX_LISTED_REJECTIONS)
        .forEach(rejected -> out.println("  excluded " + rejected));
    long unlisted = reconciliation.rejectedCount() - MAX_LISTED_REJECTIONS;
    if (unlisted > 0) {
      out.println("  ... and " + unlisted + " more excluded records");
    }
  }
}
