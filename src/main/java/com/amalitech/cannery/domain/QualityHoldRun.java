package com.amalitech.cannery.domain;

/**
 * A run on quality hold. Held stock cannot ship yet, so its cases are counted apart from the
 * shippable totals and each held run is flagged for the morning shift.
 */
public record QualityHoldRun(String lineId, String runId, long cases) implements ProductionRun {

  public QualityHoldRun {
    RunFields.requireValid(lineId, runId, cases);
  }

  /** The note the morning shift sees for this held run. */
  public String holdNote() {
    return "Held: " + cases + " cases on " + lineId + ", run " + runId;
  }
}
