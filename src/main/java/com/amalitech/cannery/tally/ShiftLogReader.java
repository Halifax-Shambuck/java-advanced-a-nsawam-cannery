package com.amalitech.cannery.tally;

import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.io.LogLocation;
import com.amalitech.cannery.io.LogOpener;
import com.amalitech.cannery.parsing.MalformedRecordException;
import com.amalitech.cannery.parsing.ShiftLogFormat;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** Reads one shift log, line by line, into a tally. */
public final class ShiftLogReader {

  private final LogOpener logOpener;
  private final ShiftLogFormat format;

  public ShiftLogReader(LogOpener logOpener, ShiftLogFormat format) {
    this.logOpener = logOpener;
    this.format = format;
  }

  public void readInto(Path log, ProductionTally tally) {
    // Must close on every exit, a bad line mid-file included: unclosed readers exhausted the
    // server's open files.
    try (BufferedReader reader = logOpener.open(log)) {
      int lineNumber = 0;
      String line;
      while ((line = reader.readLine()) != null) {
        lineNumber++;
        tally.record(parseAt(new LogLocation(log, lineNumber), line));
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read shift log " + log, e);
    }
  }

  private ProductionRun parseAt(LogLocation location, String line) {
    try {
      return format.parse(line);
    } catch (MalformedRecordException malformed) {
      throw new MalformedRecordException(location + ": " + malformed.getMessage(), malformed);
    }
  }
}
