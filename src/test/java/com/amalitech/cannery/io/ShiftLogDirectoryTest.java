package com.amalitech.cannery.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.amalitech.cannery.testsupport.SampleLogs;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShiftLogDirectoryTest {

  @TempDir Path logDirectory;

  @Test
  void listsOnlyLogFilesInNameOrder() throws IOException {
    SampleLogs.write(logDirectory, "LINE_B_shift01.log", "x");
    SampleLogs.write(logDirectory, "LINE_A_shift02.log", "x");
    SampleLogs.write(logDirectory, "EXPECTED.txt", "x");
    SampleLogs.write(logDirectory, "LINE_A_shift01.log", "x");

    List<Path> logs = new ShiftLogDirectory(logDirectory).listLogs();

    assertEquals(
        List.of(
            logDirectory.resolve("LINE_A_shift01.log"),
            logDirectory.resolve("LINE_A_shift02.log"),
            logDirectory.resolve("LINE_B_shift01.log")),
        logs);
  }
}
