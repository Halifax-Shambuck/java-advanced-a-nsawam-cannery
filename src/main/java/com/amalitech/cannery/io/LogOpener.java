package com.amalitech.cannery.io;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Path;

/** Opens a shift log for reading. The caller owns the reader and must close it. */
@FunctionalInterface
public interface LogOpener {

  BufferedReader open(Path log) throws IOException;
}
