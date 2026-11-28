package mx.unam.csv;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class CsvReadBenchmark {
    enum SplitMode { RECORDS, RANGES }

    record Count(long records, long bytes) {
        Count plus(Count other) {
            return new Count(records + other.records, bytes + other.bytes);
        }
    }

    record Result(Count count, int fragments, long sequentialNanos, long splitNanos,
                  long workerNanos, long concurrentNanos) {}

    private CsvReadBenchmark() {}

    static Result compare(Path input, int parallelism, SplitMode mode, boolean verify)
            throws IOException, InterruptedException, ExecutionException {
        long sequentialStart = System.nanoTime();
        Count sequential = count(input, true);
        long sequentialNanos = System.nanoTime() - sequentialStart;

        long concurrentStart = System.nanoTime();
        long splitNanos;
        long workerNanos;
        int fragments;
        Count concurrent;
        long verifyNanos = 0;
        try (TemporaryDirectory temp = new TemporaryDirectory()) {
            List<Path> paths = mode == SplitMode.RANGES
                    ? CsvRangeSplitter.split(input, temp.path, parallelism)
                    : split(input, temp.path, parallelism);
            fragments = paths.size();
            long workerStart = System.nanoTime();
            splitNanos = workerStart - concurrentStart;
            concurrent = countConcurrently(paths);
            long workerEnd = System.nanoTime();
            workerNanos = workerEnd - workerStart;
            if (verify) {
                verifyFragments(input, paths);
                verifyNanos = System.nanoTime() - workerEnd;
            }
        }
        long concurrentNanos = System.nanoTime() - concurrentStart - verifyNanos;

        if (!sequential.equals(concurrent)) {
            throw new IllegalStateException("Los conteos no coinciden: " + sequential + " vs " + concurrent);
        }
        return new Result(sequential, fragments, sequentialNanos, splitNanos, workerNanos, concurrentNanos);
    }

    static Count count(Path file, boolean hasHeader) throws IOException {
        try (CsvRecordReader reader = new CsvRecordReader(file)) {
            if (hasHeader) {
                readHeader(reader);
            }
            long records = 0;
            long bytes = 0;
            for (long size; (size = reader.readRecord(null)) != -1; ) {
                records++;
                bytes += size;
            }
            return new Count(records, bytes);
        }
    }

    static List<Path> split(Path input, Path directory, int maxFragments) throws IOException {
        if (maxFragments < 1) {
            throw new IllegalArgumentException("Se necesita al menos un fragmento");
        }
        List<Path> paths = new ArrayList<>();
        long fileBytes = Files.size(input);
        try (CsvRecordReader reader = new CsvRecordReader(input)) {
            long dataBytes = fileBytes - readHeader(reader);
            long target = Math.max(1, dataBytes / maxFragments + (dataBytes % maxFragments == 0 ? 0 : 1));
            while (reader.hasNext()) {
                Path path = directory.resolve("part-" + paths.size() + ".csv");
                paths.add(path);
                try (var output = new BufferedOutputStream(Files.newOutputStream(path), 64 * 1024)) {
                    long bytes = 0;
                    // Keep whole records together, even when one exceeds the target size.
                    do {
                        bytes += reader.readRecord(output);
                    } while ((bytes < target || paths.size() == maxFragments) && reader.hasNext());
                }
            }
        }
        return paths;
    }

    static long readHeader(CsvRecordReader reader) throws IOException {
        long bytes = reader.readRecord(null);
        if (bytes == -1) {
            throw new IOException("El CSV está vacío; se esperaba un encabezado");
        }
        return bytes;
    }

    private static void verifyFragments(Path input, List<Path> fragments) throws IOException {
        long headerBytes;
        try (CsvRecordReader reader = new CsvRecordReader(input)) {
            headerBytes = readHeader(reader);
        }
        byte[] expected = new byte[64 * 1024];
        byte[] actual = new byte[expected.length];
        try (var original = new BufferedInputStream(Files.newInputStream(input), expected.length)) {
            original.skipNBytes(headerBytes);
            for (Path fragment : fragments) {
                try (var part = Files.newInputStream(fragment)) {
                    for (int n; (n = part.readNBytes(actual, 0, actual.length)) != 0; ) {
                        if (original.readNBytes(expected, 0, n) != n
                                || !Arrays.equals(expected, 0, n, actual, 0, n)) {
                            throw new IOException("Los fragmentos no reproducen los bytes de " + input);
                        }
                    }
                }
            }
            if (original.read() != -1) {
                throw new IOException("Faltan bytes al final de los fragmentos de " + input);
            }
        }
    }

    private static Count countConcurrently(List<Path> fragments) throws InterruptedException, ExecutionException {
        List<Callable<Count>> tasks = new ArrayList<>();
        for (Path fragment : fragments) {
            tasks.add(() -> count(fragment, false));
        }
        Count total = new Count(0, 0);
        for (Count count : runWorkers(tasks)) {
            total = total.plus(count);
        }
        return total;
    }

    static <T> List<T> runWorkers(List<Callable<T>> tasks) throws InterruptedException, ExecutionException {
        if (tasks.isEmpty()) {
            return List.of();
        }
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            List<T> results = new ArrayList<>(tasks.size());
            for (Future<T> result : pool.invokeAll(tasks)) {
                results.add(result.get());
            }
            return results;
        } finally {
            // Close all worker readers before deleting their files (also on interruption).
            pool.shutdownNow();
            boolean interrupted = false;
            try {
                while (!pool.isTerminated()) {
                    try {
                        pool.awaitTermination(1, TimeUnit.DAYS);
                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private static final class TemporaryDirectory implements AutoCloseable {
        private final Path path = Files.createTempDirectory("csv-benchmark-");

        TemporaryDirectory() throws IOException {}

        @Override
        public void close() throws IOException {
            try (var children = Files.newDirectoryStream(path)) {
                for (Path child : children) {
                    Files.delete(child);
                }
            }
            Files.delete(path);
        }
    }
}
