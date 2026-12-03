package com.amalitech.cannery.tally;

import com.amalitech.cannery.io.LogLocation;

/** A shift-log line that could not be counted, kept with its location so someone can fix it. */
public record RejectedRecord(LogLocation location, String reason) {

  @Override
  public String toString() {
    return location + ": " + reason;
  }
}
