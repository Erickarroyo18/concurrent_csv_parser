import java.io.IOException;
import java.io.BufferedReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Herramientas de medición y análisis que usan la aplicación real (solo JDK, multiplataforma).
 * Se ejecutan con el lanzador de archivos fuente de Java 21, sin compilar aparte:
 *
 *   java scripts/Herramientas.java benchmark   <dataset.csv> [repeticiones=5] [criterio="col4 = 1"] [salida.csv]
 *   java scripts/Herramientas.java estadisticas <dataset.csv> [directorio_salida]
 *   java scripts/Herramientas.java productos    <dataset.csv> [directorio_salida] [minimo_compras=1000]
 *
 * Variables de entorno opcionales:
 *   KS=\"1 2 3 4\"     multiplicadores a probar (benchmark)
 *   POSICIONES=\"1 2 ..\" posiciones del carrito a analizar (estadisticas)
 *   CLASES=dir         clases ya compiladas (si solo hay JRE); si no, se compila el código fuente
 *   TMPDIR=dir         carpeta de trabajo (p. ej. /dev/shm para medir con fragmentos en RAM)
 */
public class Herramientas {

    private static Path raiz;
    private static Path clases;
    private static Path trabajo;

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            uso();
            return;
        }
        raiz = Paths.get("").toAbsolutePath();
        if (!Files.isDirectory(raiz.resolve("concurrent-csv-processor/src/main"))) {
            // Se permite invocarlo desde scripts/ o desde la raíz del repositorio.
            Path padre = raiz.getParent();
            if (padre != null && Files.isDirectory(padre.resolve("concurrent-csv-processor/src/main"))) {
                raiz = padre;
            } else {
                throw new IllegalStateException("Ejecute desde la raíz del repositorio.");
            }
        }
        Path dataset = Paths.get(args[1]).toAbsolutePath();
        if (!Files.isRegularFile(dataset)) {
            throw new IllegalArgumentException("No existe el dataset: " + dataset);
        }

        trabajo = Files.createTempDirectory(carpetaBase(), "herramientas_");
        try {
            if (args[0].equals("productos")) {
                productos(dataset, args);   // lee el CSV directamente; no usa la app
                return;
            }
            clases = prepararClases();
            switch (args[0]) {
                case "benchmark" -> benchmark(dataset, args);
                case "estadisticas" -> estadisticas(dataset, args);
                default -> uso();
            }
        } finally {
            borrar(trabajo);
        }
    }

    private static void uso() {
        System.out.println("Uso:");
        System.out.println("  java scripts/Herramientas.java benchmark    <dataset.csv> [reps=5] [criterio=\"col4 = 1\"] [salida.csv]");
        System.out.println("  java scripts/Herramientas.java estadisticas <dataset.csv> [directorio_salida]");
        System.out.println("  java scripts/Herramientas.java productos    <dataset.csv> [directorio_salida] [minimo_compras=1000]");
    }

    // ------------------------------------------------------------------ benchmark

    private record Config(String nombre, String k, String entradaK) {}

    private static void benchmark(Path dataset, String[] args) throws Exception {
        int reps = args.length > 2 ? Integer.parseInt(args[2]) : 5;
        String criterio = args.length > 3 ? args[3] : "col4 = 1";
        Path salida = args.length > 4
                ? Paths.get(args[4]).toAbsolutePath()
                : raiz.resolve("resultados/bench/benchmark_" + System.currentTimeMillis() / 1000 + ".csv");
        String[] ks = env("KS", "1 2 3 4").trim().split("\\s+");

        Files.createDirectories(salida.getParent());
        List<String> filas = new ArrayList<>();
        filas.add("config,k,rep,division_s,procesamiento_s,limpieza_s,total_s,lineas,aceptadas");

        List<Config> configs = new ArrayList<>();
        configs.add(new Config("secuencial", "-", null));
        for (String k : ks) configs.add(new Config("platform", k, "n"));
        for (String k : ks) configs.add(new Config("virtual", k, "s"));

        System.out.println("Calentamiento...");
        corrida(dataset, configs.get(0), criterio);   // lleva el dataset a la caché del SO; no se registra

        // Cada repetición recorre todas las configuraciones (orden intercalado).
        for (int rep = 1; rep <= reps; rep++) {
            System.out.println("Repeticion " + rep + "/" + reps);
            for (Config c : configs) {
                double[] r = corrida(dataset, c, criterio);
                double total = r[0] + r[1] + r[2];
                filas.add(String.format(Locale.ROOT, "%s,%s,%d,%s,%s,%s,%.6f,%d,%d", c.nombre(), c.k(), rep,
                        num(r[0]), num(r[1]), num(r[2]), total, (long) r[3], (long) r[4]));
                System.out.printf(Locale.ROOT, "  %s k=%s rep=%d: total=%.3fs (proc=%.3fs)%n",
                        c.nombre(), c.k(), rep, total, r[1]);
            }
        }
        Files.write(salida, filas, StandardCharsets.UTF_8);

        // Resumen: mínimo, mediana y máximo del total por configuración.
        System.out.println();
        System.out.println("Resumen (segundos, total = division + procesamiento + limpieza):");
        System.out.printf("%-10s %-3s %8s %8s %8s %10s%n", "config", "k", "min", "mediana", "max", "proc_med");
        for (Config c : configs) {
            List<Double> tot = new ArrayList<>();
            List<Double> pro = new ArrayList<>();
            for (String f : filas.subList(1, filas.size())) {
                String[] p = f.split(",");
                if (p[0].equals(c.nombre()) && p[1].equals(c.k())) {
                    tot.add(Double.parseDouble(p[6]));
                    pro.add(Double.parseDouble(p[4]));
                }
            }
            Collections.sort(tot);
            System.out.printf(Locale.ROOT, "%-10s %-3s %8.3f %8.3f %8.3f %10.3f%n", c.nombre(), c.k(),
                    tot.get(0), mediana(tot), tot.get(tot.size() - 1), mediana(pro));
        }
        System.out.println("CSV con todas las corridas: " + salida);
    }

    /** Una corrida de la app; devuelve {division, procesamiento, limpieza, leidas, aceptadas}. */
    private static double[] corrida(Path dataset, Config c, String criterio) throws Exception {
        String entrada = c.entradaK() == null
                ? "s\n" + dataset + "\nn\n1\n*\n" + criterio + "\n0\n"
                : "s\n" + dataset + "\ns\n" + c.entradaK() + "\n" + c.k() + "\n1\n*\n" + criterio + "\n0\n";
        String out = app(entrada);
        borrar(trabajo.resolve("run/resultados"));
        return new double[] {
            dec(out, "Division: ([0-9.]+)", 0),
            dec(out, "Tiempo: ([0-9.]+)", Double.NaN),
            dec(out, "Limpieza: ([0-9.]+)", 0),
            dec(out, "Leidas: ([0-9]+)", Double.NaN),
            dec(out, "Aceptadas: ([0-9]+)", Double.NaN)
        };
    }

    // --------------------------------------------------------------- estadisticas

    private static void estadisticas(Path dataset, String[] args) throws Exception {
        Path salida = args.length > 2 ? Paths.get(args[2]).toAbsolutePath() : raiz.resolve("resultados/analisis");
        String[] posiciones = env("POSICIONES", "1 2 3 4 5 6 7 8 9 10 12 15 20 25 30 40 50").trim().split("\\s+");
        Files.createDirectories(salida);

        System.out.println("== Resumen global (dataset completo)");
        List<String> global = new ArrayList<>();
        global.add("# add_to_cart_order (columna 3)");
        String out = app("s\n" + dataset + "\ns\nn\n1\n2\n*\n3\ns\ns\n90\ns\n99\nn\n0\n");
        for (String c : new String[] {"Registros", "Suma", "Minimo", "Maximo", "Media", "Varianza",
                "Desviacion estandar", "Q1", "Q2", "Q3", "Percentil 90.0", "Percentil 99.0"}) {
            global.add(c + "," + campo(c, out));
        }
        global.add("# reordered (columna 4)");
        out = app("s\n" + dataset + "\ns\nn\n1\n2\n*\n4\nn\n0\n");
        for (String c : new String[] {"Registros", "Suma", "Media", "Varianza", "Desviacion estandar"}) {
            global.add(c + "," + campo(c, out));
        }
        global.forEach(System.out::println);
        Files.write(salida.resolve("global.txt"), global, StandardCharsets.UTF_8);

        List<String> filas = new ArrayList<>();
        filas.add("posicion,registros,tasa_recompra");
        for (String k : posiciones) {
            // Búsqueda: columnas 3 y 4 (col1 = add_to_cart_order); deja un CSV filtrado con la cabecera original.
            String busq = app("s\n" + dataset + "\ns\nn\n1\n1\n3,4\ncol1 = " + k + "\n0\n");
            String aceptadas = campo("Aceptadas", busq);
            Path filtrado = masReciente(trabajo.resolve("run/resultados"), "filtrado_");
            // Estadísticas sobre el CSV filtrado: media de la columna 2 (reordered) = tasa de recompra.
            String est = app("s\n" + filtrado + "\nn\n2\n*\n2\nn\n0\n");
            String reg = campo("Registros", est);
            borrar(trabajo.resolve("run/resultados"));
            String fila = k + "," + reg + "," + campo("Media", est);
            System.out.println(fila);
            filas.add(fila);
            if (!reg.equals(aceptadas)) {
                System.err.println("  AVISO: registros (" + reg + ") != aceptadas (" + aceptadas + ") en k=" + k);
            }
        }
        Files.write(salida.resolve("por_posicion.csv"), filas, StandardCharsets.UTF_8);
        System.out.println("Listo: " + salida);
    }

    // ------------------------------------------------------------------ productos

    /**
     * Agrupa por product_id en un solo recorrido (memoria proporcional al número de productos, no de filas)
     * y escribe: top por compras, top por tasa de recompra (con un mínimo de compras) y concentración.
     */
    private static void productos(Path dataset, String[] args) throws IOException {
        Path salida = args.length > 2 ? Paths.get(args[2]).toAbsolutePath() : raiz.resolve("resultados/analisis");
        long minimo = args.length > 3 ? Long.parseLong(args[3]) : 1000;
        Files.createDirectories(salida);

        Map<Integer, long[]> porProducto = new HashMap<>();   // {compras, recompras}
        long filas = 0;
        try (BufferedReader r = Files.newBufferedReader(dataset, StandardCharsets.UTF_8)) {
            r.readLine();   // cabecera
            String linea;
            while ((linea = r.readLine()) != null) {
                int a = linea.indexOf(',');
                int b = linea.indexOf(',', a + 1);
                int c = linea.indexOf(',', b + 1);
                if (a < 0 || b < 0 || c < 0) continue;
                int id = Integer.parseInt(linea.substring(a + 1, b));
                long[] v = porProducto.computeIfAbsent(id, x -> new long[2]);
                v[0]++;
                if (linea.charAt(c + 1) == '1') v[1]++;
                filas++;
            }
        }

        List<Map.Entry<Integer, long[]>> lista = new ArrayList<>(porProducto.entrySet());
        lista.sort((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0]));

        List<String> top = new ArrayList<>();
        top.add("rango,product_id,compras,recompras,tasa_recompra");
        for (int i = 0; i < Math.min(20, lista.size()); i++) {
            long[] v = lista.get(i).getValue();
            top.add(String.format(Locale.ROOT, "%d,%d,%d,%d,%.6f", i + 1, lista.get(i).getKey(), v[0], v[1],
                    (double) v[1] / v[0]));
        }
        Files.write(salida.resolve("productos_top_compras.csv"), top, StandardCharsets.UTF_8);

        List<Map.Entry<Integer, long[]>> filtrados = new ArrayList<>();
        for (Map.Entry<Integer, long[]> e : lista) if (e.getValue()[0] >= minimo) filtrados.add(e);
        filtrados.sort((x, y) -> Double.compare((double) y.getValue()[1] / y.getValue()[0],
                (double) x.getValue()[1] / x.getValue()[0]));
        List<String> rec = new ArrayList<>();
        rec.add("rango,product_id,compras,recompras,tasa_recompra");
        for (int i = 0; i < Math.min(20, filtrados.size()); i++) {
            long[] v = filtrados.get(i).getValue();
            rec.add(String.format(Locale.ROOT, "%d,%d,%d,%d,%.6f", i + 1, filtrados.get(i).getKey(), v[0], v[1],
                    (double) v[1] / v[0]));
        }
        Files.write(salida.resolve("productos_top_recompra.csv"), rec, StandardCharsets.UTF_8);

        // Concentración: parte de las compras que acumula el x % de productos más comprados.
        int n = lista.size();
        List<String> conc = new ArrayList<>();
        conc.add("porcentaje_productos,productos,porcentaje_compras");
        double[] cortes = {0.1, 0.5, 1, 2, 5, 10, 20, 30, 50, 100};
        long acumulado = 0;
        int i = 0;
        for (double corte : cortes) {
            int hasta = (int) Math.ceil(n * corte / 100.0);
            while (i < hasta) acumulado += lista.get(i++).getValue()[0];
            conc.add(String.format(Locale.ROOT, "%s,%d,%.4f", corte, hasta, 100.0 * acumulado / filas));
        }
        Files.write(salida.resolve("productos_concentracion.csv"), conc, StandardCharsets.UTF_8);

        // Resumen: tasa de recompra por producto entre los que tienen al menos "minimo" compras.
        List<Double> tasas = new ArrayList<>();
        for (Map.Entry<Integer, long[]> e : filtrados) tasas.add((double) e.getValue()[1] / e.getValue()[0]);
        Collections.sort(tasas);
        List<String> resumen = new ArrayList<>();
        resumen.add("filas," + filas);
        resumen.add("productos_distintos," + n);
        resumen.add("compras_por_producto_media," + String.format(Locale.ROOT, "%.4f", (double) filas / n));
        resumen.add("compras_por_producto_mediana," + mediana(compras(lista)));
        resumen.add("compras_maximo," + lista.get(0).getValue()[0]);
        resumen.add("minimo_compras_para_tasa," + minimo);
        resumen.add("productos_con_minimo," + tasas.size());
        if (!tasas.isEmpty()) {
            resumen.add(String.format(Locale.ROOT, "tasa_por_producto_min,%.4f", tasas.get(0)));
            resumen.add(String.format(Locale.ROOT, "tasa_por_producto_mediana,%.4f", mediana(tasas)));
            resumen.add(String.format(Locale.ROOT, "tasa_por_producto_max,%.4f", tasas.get(tasas.size() - 1)));
        }
        Files.write(salida.resolve("productos_resumen.txt"), resumen, StandardCharsets.UTF_8);

        resumen.forEach(System.out::println);
        System.out.println("-- top 10 por compras");
        top.subList(0, Math.min(11, top.size())).forEach(System.out::println);
        System.out.println("-- top 10 por recompra (minimo " + minimo + " compras)");
        rec.subList(0, Math.min(11, rec.size())).forEach(System.out::println);
        System.out.println("-- concentracion");
        conc.forEach(System.out::println);
        System.out.println("Listo: " + salida);
    }

    private static List<Double> compras(List<Map.Entry<Integer, long[]>> lista) {
        List<Double> v = new ArrayList<>();
        for (Map.Entry<Integer, long[]> e : lista) v.add((double) e.getValue()[0]);
        return v;
    }

    // ------------------------------------------------------------------- soporte

    /** Compila el código fuente con el compilador del JDK, o usa CLASES si solo hay JRE. */
    private static Path prepararClases() throws IOException {
        String dado = System.getenv("CLASES");
        if (dado != null && !dado.isBlank()) {
            return Paths.get(dado).toAbsolutePath();
        }
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) {
            throw new IllegalStateException("No hay compilador (JRE): defina CLASES con las clases ya compiladas.");
        }
        Path destino = trabajo.resolve("cls");
        Files.createDirectories(destino);
        List<String> argumentos = new ArrayList<>(List.of("-encoding", "UTF-8", "-d", destino.toString()));
        try (Stream<Path> s = Files.walk(raiz.resolve("concurrent-csv-processor/src/main"))) {
            s.filter(p -> p.toString().endsWith(".java")).forEach(p -> argumentos.add(p.toString()));
        }
        if (javac.run(null, null, null, argumentos.toArray(new String[0])) != 0) {
            throw new IllegalStateException("Falló la compilación de la aplicación.");
        }
        return destino;
    }

    /** Ejecuta la aplicación con la entrada dada (como si se escribiera en el menú) y devuelve su salida. */
    private static String app(String entrada) throws IOException, InterruptedException {
        Path run = trabajo.resolve("run");
        Files.createDirectories(run);
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(java, "-cp", clases.toString(), "mx.unam.App")
                .directory(run.toFile())
                .redirectErrorStream(true)
                .start();
        try (OutputStream os = p.getOutputStream()) {
            os.write(entrada.getBytes(StandardCharsets.UTF_8));
        }
        String salida = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor();
        // Limpia los fragmentos que pudiera dejar la app; la carpeta resultados la limpia quien llama.
        try (Stream<Path> s = Files.list(run)) {
            for (Path t : s.filter(x -> x.getFileName().toString().startsWith("temp_chunks_")).toList()) {
                borrar(t);
            }
        }
        return salida;
    }

    private static Path masReciente(Path dir, String prefijo) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().startsWith(prefijo))
                    .max(Comparator.comparingLong(p -> p.toFile().lastModified()))
                    .orElseThrow(() -> new IllegalStateException("No se generó el CSV filtrado en " + dir));
        }
    }

    // Algunos resultados (percentiles) salen pegados a un aviso, no al inicio de línea.
    private static String campo(String nombre, String texto) {
        Matcher m = Pattern.compile(Pattern.quote(nombre) + ": (\\S+)").matcher(texto);
        return m.find() ? m.group(1) : "";
    }

    private static double dec(String texto, String regex, double porDefecto) {
        Matcher m = Pattern.compile(regex).matcher(texto);
        return m.find() ? Double.parseDouble(m.group(1)) : porDefecto;
    }

    private static double mediana(List<Double> ordenada) {
        int n = ordenada.size();
        List<Double> v = new ArrayList<>(ordenada);
        Collections.sort(v);
        return n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2;
    }

    private static String num(double d) {
        return Double.isNaN(d) ? "" : String.format(Locale.ROOT, "%s", d);
    }

    private static String env(String nombre, String defecto) {
        String v = System.getenv(nombre);
        return v == null || v.isBlank() ? defecto : v;
    }

    /** Carpeta donde se crean los temporales: TMPDIR si existe (p. ej. /dev/shm), si no la del sistema. */
    private static Path carpetaBase() {
        String t = System.getenv("TMPDIR");
        if (t != null && !t.isBlank() && Files.isDirectory(Paths.get(t))) {
            return Paths.get(t);
        }
        return Paths.get(System.getProperty("java.io.tmpdir"));
    }

    private static void borrar(Path p) {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted(Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
        } catch (IOException ignorado) {
            // Mejor esfuerzo.
        }
    }
}
