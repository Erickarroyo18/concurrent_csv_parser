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
        if (args.length < 1 || args.length > 2) {
            usage();
            System.exit(2);
        }

        try {
            int threads = args.length == 2 ? Integer.parseInt(args[1])
                    : Runtime.getRuntime().availableProcessors();
            if (threads < 1) {
                throw new IllegalArgumentException("El número de hilos debe ser positivo");
            }
            var result = CsvReadBenchmark.compare(Path.of(args[0]), threads);
            System.out.printf(Locale.ROOT, "Registros: %d | Bytes de datos: %d%n",
                    result.count().records(), result.count().bytes());
            System.out.printf(Locale.ROOT, "Hilos solicitados: %d | Fragmentos: %d%n", threads, result.fragments());
            printRate("Secuencial", result.sequentialNanos(), result.count().records());
            System.out.printf(Locale.ROOT, "División secuencial: %.3f ms%n", millis(result.splitNanos()));
            printRate("Lectura de fragmentos (pool)", result.workerNanos(), result.count().records());
            printRate("Concurrente total (división + pool + limpieza)", result.concurrentNanos(), result.count().records());
            System.out.println("Los dos modos coinciden en registros y bytes de datos.");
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
        System.out.println("Uso: java mx.unam.csv.App <archivo.csv> [hilos]");
    }

    private static void printRate(String label, long nanos, long records) {
        double rate = records * 1_000_000_000.0 / Math.max(1, nanos);
        System.out.printf(Locale.ROOT, "%s: %.3f ms | %.0f registros/s%n", label, millis(nanos), rate);
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }
}
