package com.amalitech.cannery.io;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Opens shift logs and counts how many readers were opened and closed, so the stress harness can
 * prove that no file handle is left open.
 */
public final class TrackedLogOpener implements LogOpener {

  private final AtomicInteger openedCount = new AtomicInteger();
  private final AtomicInteger closedCount = new AtomicInteger();

  @Override
  public BufferedReader open(Path log) throws IOException {
    Reader source = new InputStreamReader(Files.newInputStream(log), StandardCharsets.UTF_8);
    BufferedReader reader = new CountingReader(source);
    // Counted only after the file really opened, so a failed open is not reported as a leak.
    openedCount.incrementAndGet();
    return reader;
  }

  public int openedCount() {
    return openedCount.get();
  }

  public int closedCount() {
    return closedCount.get();
  }

  private final class CountingReader extends BufferedReader {

    CountingReader(Reader source) {
      super(source);
    }

    @Override
    public void close() throws IOException {
      closedCount.incrementAndGet();
      super.close();
    }
  }
}
