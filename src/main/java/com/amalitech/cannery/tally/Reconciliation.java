package com.amalitech.cannery.tally;

import java.util.Comparator;
import java.util.List;

/**
 * Proof that every record read was counted exactly once: as a standard run, as a quality-hold run,
 * or as a rejected line listed by file and line number. The plant re-counts by hand because it
 * cannot see that nothing was lost; this is what lets it stop.
 *
 * @param recordsRead lines read from all shift logs
 * @param standardRecords lines counted as standard runs
 * @param heldRecords lines counted as quality-hold runs
 * @param rejectedRecords lines that could not be counted, in file and line order
 */
public record Reconciliation(
    long recordsRead,
    long standardRecords,
    long heldRecords,
    List<RejectedRecord> rejectedRecords) {

  private static final Comparator<RejectedRecord> BY_LOCATION =
      Comparator.comparing((RejectedRecord rejected) -> rejected.location().log())
          .thenComparingInt(rejected -> rejected.location().lineNumber());

  // Workers reject lines in whatever order the threads run; sorting makes the report the same
  // every night for the same data.
  public Reconciliation {
    rejectedRecords = rejectedRecords.stream().sorted(BY_LOCATION).toList();
  }

  public long rejectedCount() {
    return rejectedRecords.size();
  }

  public long recordsAccountedFor() {
    return standardRecords + heldRecords + rejectedCount();
  }

  public boolean reconciles() {
    return recordsRead == recordsAccountedFor();
  }

  /** True when every record read was counted and none had to be excluded. */
  public boolean isClean() {
    return reconciles() && rejectedRecords.isEmpty();
  }
}
