package com.amalitech.cannery.domain;

/** The validation every kind of production run shares, kept in one place. */
final class RunFields {

  private RunFields() {}

  static void requireValid(String lineId, String runId, long cases) {
    requireText(lineId, "line id");
    requireText(runId, "run id");
    if (cases < 0) {
      throw new IllegalArgumentException("cases must not be negative: " + cases);
    }
  }

  private static void requireText(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
  }
}
