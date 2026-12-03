package com.amalitech.cannery.io;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The folder holding one day's shift logs. */
public final class ShiftLogDirectory {

  private static final String LOG_PATTERN = "*.log";

  private final Path directory;

  public ShiftLogDirectory(Path directory) {
    this.directory = directory;
  }

  /** Every shift log in the folder, in name order. */
  public List<Path> listLogs() throws IOException {
    List<Path> logs = new ArrayList<>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, LOG_PATTERN)) {
      entries.forEach(logs::add);
    }
    logs.sort(Comparator.naturalOrder());
    return List.copyOf(logs);
  }
}
