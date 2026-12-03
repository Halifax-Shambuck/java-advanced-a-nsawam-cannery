package com.amalitech.cannery.domain;

/** A standard run: its cases are shippable and count towards its production line's total. */
public record StandardRun(String lineId, String runId, long cases) implements ProductionRun {

  public StandardRun {
    RunFields.requireValid(lineId, runId, cases);
  }
}
