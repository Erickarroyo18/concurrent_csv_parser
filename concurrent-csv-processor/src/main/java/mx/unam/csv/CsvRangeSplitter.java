package mx.unam.csv;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

/** Fast path for inputs known to have one CSV record per physical line. */
final class CsvRangeSplitter {
    private record Range(long start, long end) {}

    private CsvRangeSplitter() {}

    static List<Path> split(Path input, Path directory, int maxFragments)
            throws IOException, InterruptedException, ExecutionException {
        if (maxFragments < 1) {
            throw new IllegalArgumentException("Se necesita al menos un fragmento");
        }
        long headerEnd;
        try (CsvRecordReader reader = new CsvRecordReader(input)) {
            headerEnd = CsvReadBenchmark.readHeader(reader);
        }

        List<Range> ranges = new ArrayList<>();
        try (FileChannel source = FileChannel.open(input, READ)) {
            long end = source.size();
            long dataBytes = end - headerEnd;
            int parts = (int) Math.min(maxFragments, dataBytes);
            long start = headerEnd;
            ByteBuffer scratch = ByteBuffer.allocate(8 * 1024);
            for (int i = 1; i < parts && start < end; i++) {
                long target = headerEnd + (dataBytes / parts) * i + (dataBytes % parts) * i / parts;
                if (target <= start) {
                    continue; // The previous cut already moved past this target.
                }
                long cut = lineBoundary(source, scratch, target);
                ranges.add(new Range(start, cut));
                start = cut;
            }
            if (start < end) {
                ranges.add(new Range(start, end));
            }
        }

        List<Callable<Path>> tasks = new ArrayList<>();
        for (Range range : ranges) {
            Path fragment = directory.resolve("part-" + tasks.size() + ".csv");
            tasks.add(() -> {
                copy(input, range, fragment);
                return fragment;
            });
        }
        return CsvReadBenchmark.runWorkers(tasks);
    }

    // Inspect target - 1 so an existing boundary is preserved, and keep CRLF together.
    private static long lineBoundary(FileChannel source, ByteBuffer buffer, long target) throws IOException {
        long offset = target - 1;
        boolean afterCr = false;
        source.position(offset);
        while (true) {
            buffer.clear();
            if (source.read(buffer) == -1) {
                return offset;
            }
            buffer.flip();
            while (buffer.hasRemaining()) {
                byte next = buffer.get();
                if (afterCr) {
                    return next == '\n' ? offset + 1 : offset;
                }
                offset++;
                if (next == '\n') {
                    return offset;
                }
                afterCr = next == '\r';
            }
        }
    }

    private static void copy(Path input, Range range, Path fragment) throws IOException {
        try (FileChannel source = FileChannel.open(input, READ);
             FileChannel output = FileChannel.open(fragment, CREATE_NEW, WRITE)) {
            ByteBuffer fallback = null;
            long position = range.start();
            while (position < range.end()) {
                long remaining = range.end() - position;
                long copied = source.transferTo(position, remaining, output);
                if (copied == 0) {
                    if (fallback == null) {
                        fallback = ByteBuffer.allocate(64 * 1024);
                    }
                    fallback.clear().limit((int) Math.min(fallback.capacity(), remaining));
                    copied = source.read(fallback, position);
                    if (copied <= 0) {
                        throw new EOFException("No se pudo leer el rango completo de " + input);
                    }
                    fallback.flip();
                    while (fallback.hasRemaining()) {
                        output.write(fallback);
                    }
                }
                position += copied;
            }
        }
    }
}
