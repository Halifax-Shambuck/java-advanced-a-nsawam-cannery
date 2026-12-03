# DIAGNOSIS: Nsawam Cannery nightly production tally

Written after running the starter and its stress mode, and committed **before any code change**.
Raw outputs are in `evidence/before/`. The correct answer was checked independently of the Java
code (`evidence/expected-totals.txt`, computed with `awk`): LINE_A 272569, LINE_B 275978,
LINE_C 273710, grand 822257, held 73815 cases, 740 held runs. All 9,000 records in `data/` are
well-formed (checked with a regex), so every failure below comes from the code, not the data.

## 1. What I observed

| Command | Wrong runs | Runs with a crashed worker | Readers opened / closed |
|---|---|---|---|
| `stress 200 16` (run 1) | 200 / 200 | 32 | 30000 / **0** |
| `stress 200 16` (run 2) | 200 / 200 | 37 | 30000 / **0** |
| `stress 200 16` (run 3) | 200 / 200 | 31 | 30000 / **0** |
| `stress 500 8` | 499 / 500 | 68 | 75000 / **0** |
| `stress 200 2` | 199 / 200 | 16 | 30000 / **0** |
| `stress 50 1` | **0** / 50 | 0 | 7500 / **0** |
| `run` x3 (8 threads) | 3 / 3: grand 731338, 681109, 688600 | 20-31 `ConcurrentModificationException` traces each | n/a |

What this tells me:

- **Deterministic:** the reader leak. Every reader ever opened stays open (`closed: 0`), even on 1 thread.
- **Load-only:** wrong totals, wrong held-run counts and crashes. With 1 thread, 50 out of 50 runs are
  correct; with 2 threads almost every run is wrong. The defects need two threads touching the same
  data at the same time.
- **Intermittent:** the wrong numbers differ on every run (e.g. grand 660289, 787533, 810134 ...), and
  sometimes one figure is right while another is wrong in the same run (run 2: held cases correct,
  notes 650 / 740). That is the signature of races decided by thread scheduling, not of a fixed logic error.
- **The crash** is always `java.util.ConcurrentModificationException` at `BatchTally.addWarning`
  (line 62), raised from `processFile` (line 52): 89 traces across three plain runs, and no other
  exception type.
- **Wrong runs far outnumber crashed runs** (200 wrong vs ~33 crashed). So most wrong totals come
  from silent lost updates, not crashes.
- **The harness under-counts crashes.** A pool thread that dies can signal "finished" to the pool
  before its uncaught-exception handler runs, so `awaitTermination` returns and the crash is counted
  against the next run or not at all. The "crashed" column is a lower bound.

## 2. Defects, root causes and mechanisms

### D1: task failures are lost and partial totals are reported as final (lines 55-56, 71)
- **Mechanism:** `pool.execute(() -> processFile(f))` gives the caller no handle on the task. When a
  task throws (here the `ConcurrentModificationException` from D4), the worker thread dies, the
  exception goes to the default handler (a stack trace on stderr, or a counter in stress mode), and
  **the rest of that file is never read**. `tally()` does not know and returns totals anyway.
  Separately, `catch (IOException e) { System.out.println(...) }` skips a whole unreadable file and
  continues: the night's report silently leaves that file out.
- **Why intermittent:** it only happens when another defect throws, which only happens under load (D4).
- **Risk:** the report looks complete but is missing records, and nothing in it says so. This is the
  "off by a few cases" that nobody can explain.

### D2: lost updates on the per-line totals (line 49)
- **Mechanism:** `totals.put(key, totals.getOrDefault(key, 0L) + value)` is a read-modify-write in
  three steps (read, add, write) on a plain `HashMap`. Two threads read the same old value, both add,
  and the second write overwrites the first, so one record's cases disappear. `HashMap` is also
  not safe for concurrent writes at all (its internal table can be corrupted while it is being
  built or resized). Declaring the field `final` does not help: `final` fixes the *reference*, not the
  contents of the map.
- **Why intermittent / load-only:** the loss needs two threads to interleave in the few nanoseconds
  between the read and the write, for the same line. Only 3 keys exist (LINE_A/B/C), so with 16 threads
  collisions are very common; with 1 thread they are impossible.
- **Risk:** shippable cases under-reported to the morning shift; planning, dispatch and stock records
  are based on wrong numbers.

### D3: lost updates on held cases (line 51)
- **Mechanism:** `heldCases = heldCases + value` is the same read-modify-write on a plain `long`
  field shared by all threads. There is also no visibility guarantee: without synchronisation the
  Java memory model allows a thread to work with a stale value of the field.
- **Why intermittent:** same timing window as D2; held records are only ~8% of records, so collisions
  are rarer, which is why "held cases" is sometimes right while other figures are wrong.
- **Risk:** **food safety.** Quality-hold stock must not ship. If the held total is lower than what is
  actually on hold, the plant believes less stock is held than really is, and reconciling the
  warehouse against the report will "find" held cases that look like shippable stock.

### D4: unsafe held-run notes list: lost notes, duplicates, and the crash (lines 60-66)
- **Mechanism:** three problems on one `ArrayList` shared by all threads:
  1. **Check-then-act race:** `addWarning` checks "is this note already present?" and then adds; another
     thread can add between the check and the act, which allows duplicates.
  2. **Unsafe `add`:** `ArrayList.add` does `elementData[size] = e; size = size + 1` without
     synchronisation. Two threads can write the same slot (a note is lost) or race on growing the
     internal array.
  3. **Iterating while another thread modifies:** the `for (String w : warnings)` loop uses an iterator
     that checks a modification counter. When another thread adds during the loop, the iterator throws
     `ConcurrentModificationException`. **This is the crash.**
  The duplicate check is also a linear scan, O(n²) over the night.
- **Why intermittent:** it needs one thread to iterate while another adds. More threads and more held
  runs make it more likely; with 1 thread it never happens.
- **Risk:** the morning shift's list of held runs is incomplete (only 413 of 740 notes in one run), so
  held stock can go unflagged. Each crash also triggers D1 and silently drops the rest of a file.

### D5: log readers are never closed: file-handle leak (line 40)
- **Mechanism:** `processFile` opens a `BufferedReader` over a `FileReader` and never calls `close()`,
  on either the normal path or the error path. Each open file holds an operating-system file
  descriptor. The OS allows a process only a limited number. The descriptor is released only if the
  garbage collector happens to clean up the abandoned reader object, which is not guaranteed and not timely.
- **Why it appears "after a while":** the leak is **deterministic** (every file, every run), but it only
  becomes visible once enough handles have accumulated, faster than GC frees them, to reach the OS
  limit. That is the "too many open files" after the job has run for a while.
- **Risk:** the whole job halts, so no report at all. Loud, but it stops the business process.

### D6: the executor's shutdown result is ignored (lines 70-73)
- **Mechanism:** `awaitTermination(1, MINUTES)` returns `false` if tasks are still running after the
  timeout. The return value is ignored, so `tally()` would sum `totals` while workers are still
  writing (a partial, racing read). Also, if `listData()` throws, `shutdown()` is never called and
  the pool's threads stay alive.
- **Why load-only:** only happens when the job takes more than a minute, i.e. a slow disk, a big day or
  a busy server. Not seen with this data set, but nothing prevents it.
- **Risk:** on a heavy night, an unfinished report is printed as final.

### D7: unknown run types are silently dropped (lines 48-53)
- **Mechanism:** `if STANDARD ... else if QUALITY_HOLD ...` has no `else`. Any other type, including
  the planned **REWORK** runs or a typo, is ignored with no error. Run types are raw strings, so the
  compiler cannot help.
- **Why it matters now:** deterministic the moment a REWORK line appears. This is exactly how "past
  changes quietly broke the counting".
- **Risk:** rework output vanishes from the report without anyone noticing.

## 3. Ranking by risk to this business

| Rank | Defect | Why this rank |
|---|---|---|
| 1 | **D3 + D4: held stock under-reported** | Food-safety and recall risk. Held stock that is missing from the held total or the held-run list can be treated as shippable. Silent. |
| 2 | **D1: lost failures, partial totals reported as complete** | Turns every crash into a silently wrong report. It is why nobody trusts the numbers, and why the team re-counts by hand. |
| 3 | **D2: lost updates on line totals** | Wrong every run under load; silent; corrupts the main figure the morning shift uses. |
| 4 | **D7: unknown types dropped** | Not active today, certain to bite when REWORK arrives. Silent. |
| 5 | **D5: reader leak** | Deterministic and eventually stops the job, but **loud**: someone notices immediately. |
| 6 | **D6: shutdown result ignored** | Needs an unusually slow night to happen. |

**Most dangerous for Nsawam Cannery:** the silent under-reporting of quality-hold stock (D3 with D4,
made invisible by D1). A canning plant's worst outcome is not a missing report, but a report that
looks right while held product is counted wrongly and could ship. Loud failures (D5) cost a morning;
silent ones can cost a recall.

## 4. Fix plan (one defect per commit, stress re-run after each)

1. D5: try-with-resources around the reader (NIO.2 `Files.newBufferedReader`).
2. D4: notes in a concurrent set (`ConcurrentHashMap.newKeySet()`), with no list scan.
3. D2: `ConcurrentHashMap.merge(line, cases, Long::sum)`: atomic per key.
4. D3: `LongAdder` for held cases.
5. D1: `submit` + `Future.get()`, so task failures are raised with the file name, never swallowed.
6. D6: try-with-resources on the `ExecutorService`, so the pool always shuts down and finishes before reading.
7. D7: a sealed `ProductionRun` hierarchy with an exhaustive `switch` (no `default`).

Evidence after each fix, design notes and the improvement are added to this file as the work proceeds.
