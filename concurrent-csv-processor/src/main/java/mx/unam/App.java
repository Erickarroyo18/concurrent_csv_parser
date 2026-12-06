package mx.unam;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

import mx.unam.controladores.Consulta;
import mx.unam.controladores.Menu;
import mx.unam.csv.Csv;
import mx.unam.csv.DivisorArchivo;
import mx.unam.manejadorTrabajador.Manager;
import mx.unam.manejadorTrabajador.Procesador;
import mx.unam.manejadorTrabajador.Secuencial;
import mx.unam.operaciones.Estadigrafo;
import mx.unam.operaciones.Filtro;

public class App {

    private static final File RESULTADOS = new File("resultados");

    public static void main(String[] args) {

        Menu menu = new Menu();

        try {
            File[] archivos = menu.seleccionarEntradas();

            // El usuario respondió "n": termina la ejecución.
            if (archivos == null) {
                System.out.println("Ejecucion terminada.");
                return;
            }

            int total = Csv.separar(leerCabecera(archivos[0])).length;

            boolean conHilos = menu.confirmar("¿Procesar con hilos (Manager-Worker)?");
            boolean hilosVirtuales = conHilos && menu.confirmar("¿Usar hilos virtuales (Java 21)?");
            Procesador procesador = conHilos ? new Manager(hilosVirtuales) : new Secuencial();

            File carpetaTemp = new File("temp_chunks_" + System.currentTimeMillis());
            // Red de seguridad: si el proceso termina por Ctrl+C o una señal, también se borra.
            Thread limpiezaForzada = new Thread(() -> DivisorArchivo.limpiar(carpetaTemp));
            Runtime.getRuntime().addShutdownHook(limpiezaForzada);

            try {
                if (conHilos && archivos.length == 1) {
                    int nucleos = Runtime.getRuntime().availableProcessors();
                    int fragmentos = nucleos * menu.solicitarMultiplicador();
                    System.out.println("Dividiendo archivo en " + fragmentos + " fragmentos temporales...");
                    long t0 = System.nanoTime();
                    archivos = DivisorArchivo.dividir(archivos[0], carpetaTemp, fragmentos);
                    System.out.printf("Division: %.6f s%n", (System.nanoTime() - t0) / 1E9);
                }

                // Con hilos, cada archivo CSV tiene su propio Trabajador.
                int hilos = conHilos ? archivos.length : 1;

                menu.mostrarConfiguracion(
                        archivos,
                        total,
                        Runtime.getRuntime().availableProcessors(),
                        hilos);

                RESULTADOS.mkdirs();

                int opcion;
                while ((opcion = menu.solicitarTipoConsulta()) != 0) {
                    try {
                        if (opcion == 1) {
                            busqueda(menu, procesador, archivos, total);
                        } else {
                            estadisticas(menu, procesador, archivos, total);
                        }
                    } catch (IOException | IllegalArgumentException | IllegalStateException e) {
                        // El error no cierra el programa: el usuario regresa al menú.
                        System.out.println("ERROR: " + e.getMessage());
                    } catch (InterruptedException e) {
                        System.out.println("Proceso interrumpido.");
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            } finally {
                // Se ejecuta con salida normal, error, EOF o excepción al dividir.
                if (carpetaTemp.exists()) {
                    long t0 = System.nanoTime();
                    DivisorArchivo.limpiar(carpetaTemp);
                    System.out.printf("Limpieza: %.6f s%n", (System.nanoTime() - t0) / 1E9);
                }
                try {
                    Runtime.getRuntime().removeShutdownHook(limpiezaForzada);
                } catch (IllegalStateException e) {
                    // La JVM ya está cerrando; el hook se encarga.
                }
            }

        } catch (IOException e) {
            System.out.println("ERROR: " + e.getMessage());
        } catch (Menu.EntradaTerminadaException e) {
            System.out.println("\nEntrada terminada.");
        }
    }
    /**
     * Lee la cabecera del primer archivo CSV y devuelve la cadena de cabecera.
     * @param menu Permitirá mostrar mensajes al usuario.
     * @param procesador Carga el procesador que manejará la ejecución de los Trabajadores.
     * @param archivos Arreglo de archivos CSV a procesar.
     * @param total Cantidad total de columnas en el CSV.
     * @throws IOException Si ocurre un error al leer la cabecera del archivo.
     * @throws InterruptedException Si ocurre una interrupción durante la ejecución de los Trabajadores.
     */
    private static void busqueda(Menu menu, Procesador procesador,
            File[] archivos, int total)
            throws IOException, InterruptedException {

        int[] columnas = menu.solicitarColumnas(total);
        Filtro filtro = menu.solicitarFiltro(columnas);

        long sello = System.currentTimeMillis();
        File salida = new File(RESULTADOS, "filtrado_" + sello + ".csv");
        File log = new File(RESULTADOS, "errores_" + sello + ".log");

        procesador.procesar(archivos, salida, log, columnas, filtro);

        menu.mostrarArchivoSalida(salida.getPath());
        System.out.println("Log de errores: " + log.getPath());
    }

    /**
     * Calcula estadísticas sobre los archivos CSV y escribe los resultados en un archivo de salida.
     * @param menu Permitirá mostrar mensajes al usuario.
     * @param procesador Carga el procesador que manejará la ejecución de los Trabajadores.
     * @param archivos Arreglo de archivos CSV a procesar.
     * @param total Cantidad total de columnas en el CSV.
     * @throws IOException Si ocurre un error al leer la cabecera del archivo.
     * @throws InterruptedException Si ocurre una interrupción durante la ejecución de los Trabajadores.
     */
    private static void estadisticas(Menu menu, Procesador procesador,
            File[] archivos, int total)
            throws IOException, InterruptedException {

        int[] columnas = menu.solicitarColumnas(total);

        // Devuelve el índice base 0 del CSV.
        int indice = menu.solicitarColumnaMetrica(columnas);

        boolean conOrden = menu.solicitarMetricasDeOrden();
        String operacion = conOrden ? "mediana" : "media";

        long sello = System.currentTimeMillis();
        File salida = new File(RESULTADOS, "estadisticas_" + sello + ".txt");
        File log = new File(RESULTADOS, "errores_" + sello + ".log");

        // Consulta espera la columna en base 1 y le resta 1 internamente.
        Estadigrafo global = procesador.analizar(
                archivos, salida, log, new Consulta(operacion, indice + 1, 0));

        menu.mostrarEstadisticas(global, conOrden);
        System.out.println("Log de errores: " + log.getPath());
    }

    /**
     * Lee la cabecera del primer archivo CSV y devuelve la cadena de cabecera.
     * @param archivo Archivo CSV del cual se leerá la cabecera.
     * @return La cadena de cabecera del archivo CSV.
     * @throws IOException Si ocurre un error al leer la cabecera del archivo.
     */
    private static String leerCabecera(File archivo) throws IOException {

        try (BufferedReader lector = new BufferedReader(new FileReader(archivo))) {

            String cabecera = lector.readLine();

            if (cabecera == null || cabecera.trim().isEmpty()) {
                throw new IOException("Falta la cabecera en " + archivo);
            }
            return cabecera;
        }
    }
}