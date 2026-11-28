package mx.unam.csv;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

public class App {
    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            usage();
            return;
        }
        if (args.length < 1) {
            usage();
            System.exit(2);
        }

        try {
            int threads = Runtime.getRuntime().availableProcessors();
            int index = 1;
            if (index < args.length && !args[index].startsWith("--")) {
                threads = Integer.parseInt(args[index++]);
            }
            if (threads < 1) {
                throw new IllegalArgumentException("El número de hilos debe ser positivo");
            }
            var mode = CsvReadBenchmark.SplitMode.RECORDS;
            boolean verify = false;
            for (; index < args.length; index++) {
                switch (args[index]) {
                    case "--ranges" -> mode = CsvReadBenchmark.SplitMode.RANGES;
                    case "--verify" -> verify = true;
                    default -> throw new IllegalArgumentException("Opción desconocida: " + args[index]);
                }
            }
            var result = CsvReadBenchmark.compare(Path.of(args[0]), threads, mode, verify);
            System.out.printf(Locale.ROOT, "Registros: %d | Bytes de datos: %d%n",
                    result.count().records(), result.count().bytes());
            System.out.printf(Locale.ROOT, "Hilos solicitados: %d | Fragmentos: %d%n", threads, result.fragments());
            printRate("Secuencial", result.sequentialNanos(), result.count().records());
            String division = mode == CsvReadBenchmark.SplitMode.RANGES ? "por rangos" : "secuencial";
            System.out.printf(Locale.ROOT, "División %s: %.3f ms%n", division, millis(result.splitNanos()));
            printRate("Lectura de fragmentos (pool)", result.workerNanos(), result.count().records());
            printRate("Concurrente total (división + pool + limpieza)", result.concurrentNanos(), result.count().records());
            System.out.println("Los dos modos coinciden en registros y bytes de datos.");
            if (verify) {
                System.out.println("Verificación byte a byte: los fragmentos reconstruyen el original sin el encabezado.");
            }
        } catch (IllegalArgumentException e) {
            System.err.println("Entrada inválida: " + e.getMessage());
            System.exit(2);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Lectura interrumpida.");
            System.exit(1);
        } catch (ExecutionException e) {
            System.err.println("Falló un worker: " + e.getCause());
            System.exit(1);
        } catch (IOException | IllegalStateException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void usage() {
        System.out.println("Uso: java mx.unam.csv.App <archivo.csv> [hilos] [--ranges] [--verify]");
        System.out.println("  --ranges  Copia rangos en paralelo. Solo para CSV de un registro por línea.");
        System.out.println("  --verify  Compara los fragmentos con el original byte a byte, fuera del tiempo reportado.");
    }

    private static void printRate(String label, long nanos, long records) {
        double rate = records * 1_000_000_000.0 / Math.max(1, nanos);
        System.out.printf(Locale.ROOT, "%s: %.3f ms | %.0f registros/s%n", label, millis(nanos), rate);
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }
}
