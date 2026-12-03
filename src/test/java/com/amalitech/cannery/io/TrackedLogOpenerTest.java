package com.amalitech.cannery.io;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.amalitech.cannery.testsupport.SampleLogs;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TrackedLogOpenerTest {

  @TempDir Path logDirectory;

  private final TrackedLogOpener opener = new TrackedLogOpener();

  @Test
  void countsEveryOpenAndClose() throws IOException {
    Path log = SampleLogs.write(logDirectory, "LINE_A_shift01.log", "LINE_A,R1,STANDARD,1");

    try (BufferedReader reader = opener.open(log)) {
      assertEquals("LINE_A,R1,STANDARD,1", reader.readLine());
      assertEquals(0, opener.closedCount());
    }

    assertAll(
        () -> assertEquals(1, opener.openedCount()),
        () -> assertEquals(1, opener.closedCount()));
  }

  @Test
  void failedOpenIsNotCountedAsAnOpenReader() {
    Path missing = logDirectory.resolve("missing.log");

    assertThrows(NoSuchFileException.class, () -> opener.open(missing));

    assertEquals(0, opener.openedCount());
  }
}
