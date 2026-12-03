package com.amalitech.cannery.io;

/** One line of a shift log, with where it came from. */
public record LogLine(LogLocation location, String text) {}
