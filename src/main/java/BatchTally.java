import com.amalitech.cannery.domain.ProductionRun;
import com.amalitech.cannery.domain.QualityHoldRun;
import com.amalitech.cannery.domain.StandardRun;
import com.amalitech.cannery.parsing.ShiftLogParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

// Nsawam Cannery: nightly production tally.
// Reads the day's shift logs, one file per production line per shift, and totals
// how many cases each line produced. Quality-hold cases are counted apart, because
// held stock cannot be shipped yet. It works most nights. Run "stress" to see the
// trouble the team keeps hitting.
public class BatchTally {

    static final int FILES = 150;
    static final int RECORDS_PER_FILE = 60;
    static final Path DATA = Paths.get("data");
    static final ShiftLogParser PARSER = new ShiftLogParser();

    // Shippable cases per production line. ConcurrentHashMap.merge() adds to a line's total as one
    // atomic step per key, so two threads adding to the same line can no longer overwrite each other.
    final Map<String, Long> totals = new ConcurrentHashMap<>();
    // Quality-hold cases, counted apart. LongAdder because many threads add and the total is read
    // only once, after every task has finished; sum() is exact at that point.
    final LongAdder heldCases = new LongAdder();
    // One note per held run, for the morning shift. A concurrent set because many threads add at
    // once and a note must appear exactly once: its add() is an atomic "insert if absent".
    final Set<String> warnings = ConcurrentHashMap.newKeySet();

    // Counts every log reader opened and closed. The stress mode reports them.
    static final AtomicInteger READERS_OPENED = new AtomicInteger();
    static final AtomicInteger READERS_CLOSED = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> generate();
            case "stress" -> stress(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> new BatchTally().runOnce();
        }
    }

    // Read one log file and add its records to the shared tallies.
    void processFile(Path f) {
        try (BufferedReader r = openLog(f)) {
            String line;
            while ((line = r.readLine()) != null) {
                record(PARSER.parse(line));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read shift log " + f, e);
        }
    }

    // No default branch on purpose: adding a new kind of ProductionRun makes this switch fail to
    // compile until the new kind is counted, instead of silently dropping it.
    void record(ProductionRun run) {
        switch (run) {
            case StandardRun standard -> totals.merge(standard.lineId(), standard.cases(), Long::sum);
            case QualityHoldRun held -> {
                heldCases.add(held.cases());
                warnings.add(held.holdNote());
            }
        }
    }

    long tally(int threads) throws Exception {
        totals.clear(); heldCases.reset(); warnings.clear();
        Map<Path, Future<?>> pendingFiles = new LinkedHashMap<>();
        // close() shuts the pool down and waits for every task, on every exit path, with no
        // timeout that could expire unnoticed.
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (Path f : listData()) pendingFiles.put(f, pool.submit(() -> processFile(f)));
        }
        for (Map.Entry<Path, Future<?>> pending : pendingFiles.entrySet()) {
            awaitFile(pending.getKey(), pending.getValue());
        }
        long grand = 0;
        for (long v : totals.values()) grand += v;
        return grand;
    }

    // A file that failed must stop the night's report: partial totals printed as final are the
    // silent miscount the plant could not explain.
    static void awaitFile(Path file, Future<?> result) throws InterruptedException {
        try {
            result.get();
        } catch (ExecutionException e) {
            throw new TallyFailedException("Failed to tally shift log " + file, e.getCause());
        }
    }

    static final class TallyFailedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        TallyFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    void runOnce() throws Exception {
        long grand = tally(8);
        System.out.println("Shippable cases per line:");
        new TreeMap<>(totals).forEach((k, v) -> System.out.println("  " + k + ": " + v));
        System.out.println("Held cases: " + heldCases.sum() + " (" + warnings.size() + " held runs)");
        System.out.println("Grand shippable total: " + grand);
    }

    static BufferedReader openLog(Path f) throws IOException {
        Reader source = new InputStreamReader(Files.newInputStream(f), StandardCharsets.UTF_8);
        BufferedReader reader = new BufferedReader(source) {
            @Override public void close() throws IOException {
                READERS_CLOSED.incrementAndGet();
                super.close();
            }
        };
        // Counted only after the file really opened, so a failed open is not reported as a leak.
        READERS_OPENED.incrementAndGet();
        return reader;
    }

    static List<Path> listData() throws IOException {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DATA, "*.log")) {
            for (Path p : ds) out.add(p);
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }

    // ---------------------------------------------------------------- generate
    static void generate() throws IOException {
        Files.createDirectories(DATA);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DATA, "*.log")) {
            for (Path p : ds) Files.delete(p);
        }
        Random rnd = new Random(42);
        long expectedGrand = 0, expectedScalar = 0;
        Set<String> expectedWarnings = new HashSet<>();
        for (int i = 0; i < FILES; i++) {
            StringBuilder sb = new StringBuilder();
            String lineId = "LINE_" + (char) ('A' + (i % 3));
            int shift = i / 3 + 1;
            for (int j = 0; j < RECORDS_PER_FILE; j++) {
                String runId = lineId + "-S" + shift + "-" + (j + 1);
                long cases = 40 + rnd.nextInt(121);
                if (rnd.nextInt(12) == 0) {
                    sb.append(lineId).append(',').append(runId).append(",QUALITY_HOLD,").append(cases).append('\n');
                    expectedScalar += cases;
                    expectedWarnings.add("Held: " + cases + " cases on " + lineId + ", run " + runId);
                } else {
                    sb.append(lineId).append(',').append(runId).append(",STANDARD,").append(cases).append('\n');
                    expectedGrand += cases;
                }
            }
            Files.writeString(DATA.resolve(String.format("%s_shift%02d.log", lineId, shift)), sb.toString());
        }
        Files.writeString(DATA.resolve("EXPECTED.txt"),
                expectedGrand + "," + expectedScalar + "," + expectedWarnings.size() + "\n");
        System.out.println("Generated " + FILES + " files. Expected: grand total " + expectedGrand
                + ", held cases " + expectedScalar + ", " + expectedWarnings.size() + " held-run notes.");
    }

    // ---------------------------------------------------------------- stress
    static void stress(int runs, int threads) throws Exception {
        String[] e = Files.readString(DATA.resolve("EXPECTED.txt")).trim().split(",");
        long expGrand = Long.parseLong(e[0]), expScalar = Long.parseLong(e[1]);
        int expWarnings = Integer.parseInt(e[2]);
        READERS_OPENED.set(0);
        READERS_CLOSED.set(0);
        int wrong = 0, crashedRuns = 0, shown = 0;
        for (int i = 0; i < runs; i++) {
            BatchTally job = new BatchTally();
            long grand = -1;
            boolean crashed = false;
            try {
                grand = job.tally(threads);
            } catch (TallyFailedException failure) {
                crashed = true;
                System.out.println("run " + i + ": " + failure.getMessage() + ": " + failure.getCause());
            }
            boolean bad = grand != expGrand || job.heldCases.sum() != expScalar || job.warnings.size() != expWarnings;
            if (crashed) crashedRuns++;
            if (bad) wrong++;
            if ((crashed || bad) && shown++ < 10) {
                System.out.println("run " + i + ": grand " + grand + " (expected " + expGrand + "), held cases "
                        + job.heldCases.sum() + " (expected " + expScalar + "), held-run notes " + job.warnings.size()
                        + " (expected " + expWarnings + ")" + (crashed ? ", a worker thread crashed" : ""));
            }
        }
        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + READERS_OPENED.get() + ", closed: " + READERS_CLOSED.get());
    }
}
