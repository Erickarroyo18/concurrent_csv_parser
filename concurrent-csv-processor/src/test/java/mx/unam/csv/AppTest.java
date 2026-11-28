package mx.unam.csv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Smoke tests: run this class directly with Java 17, no external test libraries. */
public class AppTest {
    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("csv-test-");
        try {
            String header = "id,text\r\n";
            String[] rows = {"1,\"Manzana,\r\nbolsa de 6\"\r\n", "2,\"Leche \"\"entera\"\"\"\r\n", "3,café"};
            Path csv = Files.writeString(temp.resolve("quoted.csv"), header + String.join("", rows));
            // Exercise different byte targets, including cuts requested inside quoted fields.
            int dataBytes = utf8(String.join("", rows)).length;
            for (int threads = 1; threads <= dataBytes; threads++) {
                verifySplit(csv, Files.createDirectory(temp.resolve("parts-" + threads)),
                        threads, rows, dataBytes);
            }
            var comparison = CsvReadBenchmark.compare(csv, 2, CsvReadBenchmark.SplitMode.RECORDS, true);
            check(comparison.fragments() == 2 && comparison.count().records() == rows.length,
                    "La comparación debe usar dos fragmentos y contar tres registros");

            // Put CR at the end of the input buffer and LF at the start of the next one.
            String longRow = "1,\"" + "x".repeat(65_535 - utf8(header).length - 4) + "\"\r\n";
            String second = "2,z\n";
            Path boundary = Files.writeString(temp.resolve("boundary.csv"), header + longRow + second);
            verifySplit(boundary, Files.createDirectory(temp.resolve("boundary-parts")),
                    2, new String[]{longRow, second}, utf8(longRow + second).length);

            // The seven-byte case cuts between CR and LF before adjustment. Other
            // cases exercise bare CR, existing line boundaries, and a long row.
            verifyRangeCases(temp, header, new String[]{"a\r\n", "bcd"},
                    new String[]{"ab\r\n", "xyz"}, new String[]{"a\n", "b\n"},
                    new String[]{"a\r", "b\r\n", "café"}, new String[]{"z".repeat(20_000)});
            Path headerOnly = Files.writeString(temp.resolve("header.csv"), header);
            for (var mode : CsvReadBenchmark.SplitMode.values()) {
                var empty = CsvReadBenchmark.compare(headerOnly, 4, mode, true);
                check(empty.count().records() == 0 && empty.fragments() == 0,
                        "Un archivo con solo encabezado tiene cero registros y cero fragmentos");
            }

            Path malformed = Files.writeString(temp.resolve("malformed.csv"), header + "1,\"sin cierre\n2,z");
            try {
                CsvReadBenchmark.compare(malformed, 2, CsvReadBenchmark.SplitMode.RECORDS, false);
                throw new AssertionError("Se esperaba un error por comillas sin cerrar");
            } catch (IOException e) {
                check(e.getMessage().contains("sin cerrar"), "Se esperaba un error de comillas sin cerrar");
            }
            System.out.println("Pruebas CSV correctas.");
        } finally {
            try (var paths = Files.walk(temp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void verifyRangeCases(Path temp, String header, String[]... cases) throws Exception {
        for (int i = 0; i < cases.length; i++) {
            String[] rows = cases[i];
            String data = String.join("", rows);
            Path csv = Files.writeString(temp.resolve("range-" + i + ".csv"), header + data);
            for (int threads : new int[]{1, 2, 4, 8}) {
                Path directory = Files.createDirectory(temp.resolve("range-" + i + "-parts-" + threads));
                var fragments = CsvRangeSplitter.split(csv, directory, threads);
                verifyFragments(fragments, threads, rows, utf8(data).length);
                if (rows.length == 2 && threads == 2) {
                    check(fragments.size() == 2, "Se esperaban dos fragmentos en el límite de línea");
                }
            }
        }
    }

    private static void verifySplit(Path csv, Path directory, int threads, String[] rows, int dataBytes)
            throws IOException {
        verifyFragments(CsvReadBenchmark.split(csv, directory, threads), threads, rows, dataBytes);
    }

    private static void verifyFragments(List<Path> fragments, int threads, String[] rows, int dataBytes)
            throws IOException {
        check(fragments.size() <= threads, "Se excedió el máximo de fragmentos");
        int row = 0;
        int bytes = 0;
        for (Path fragment : fragments) {
            try (var reader = new CsvRecordReader(fragment)) {
                var copy = new ByteArrayOutputStream();
                check(reader.hasNext(), "Se creó un fragmento vacío");
                while (reader.readRecord(copy) != -1) {
                    check(row < rows.length && Arrays.equals(utf8(rows[row++]), copy.toByteArray()),
                            "Registro cortado, perdido, alterado o fuera de orden");
                    bytes += copy.size();
                    copy.reset();
                }
            }
        }
        check(row == rows.length && bytes == dataBytes, "Faltan registros o bytes");
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
