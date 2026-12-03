package com.amalitech.cannery.tally;

/** The night's tally could not be completed, so no totals may be reported. */
public final class TallyFailedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public TallyFailedException(String message, Throwable cause) {
    super(message, cause);
  }
}
