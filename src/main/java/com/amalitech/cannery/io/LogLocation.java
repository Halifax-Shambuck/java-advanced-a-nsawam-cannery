package com.amalitech.cannery.io;

import java.nio.file.Path;

/** A line in a shift log, shown as {@code file:line} so a person can open it and look. */
public record LogLocation(Path log, int lineNumber) {

  @Override
  public String toString() {
    return log + ":" + lineNumber;
  }
}
