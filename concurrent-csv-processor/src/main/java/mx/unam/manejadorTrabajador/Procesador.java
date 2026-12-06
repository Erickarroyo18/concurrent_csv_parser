package mx.unam.manejadorTrabajador;

import java.io.*;

import mx.unam.buffer.ArchivoCompartido;
import mx.unam.controladores.Consulta;
import mx.unam.csv.Csv;
import mx.unam.operaciones.Estadigrafo;
import mx.unam.operaciones.Filtro;

public abstract class Procesador {

    abstract void ejecutar(Trabajador[] tareas) throws InterruptedException;

    /**
     * Procesa un arreglo de archivos CSV, ya sea en modo filtrado o estadístico.
     * 
     * @param archivos Arreglo de archivos CSV a procesar.
     * @param salida   Archivo donde se guardará la salida.
     * @param log      Archivo donde se guardará el registro de operaciones.
     * @param columnas Arreglo de números de columna a procesar.
     * @param filtro   Filtro para aplicar en modo filtrado.
     * @throws IOException
     * @throws InterruptedException
     */
    public void procesar(File[] archivos, File salida, File log,
            int[] columnas, Filtro filtro)
            throws IOException, InterruptedException {

        long inicio = System.nanoTime();
        String cabecera = leerCabecera(archivos);
        String[] nombres = Csv.separar(cabecera);
        validarColumnas(columnas, nombres.length);

        ejecutarLote(inicio, archivos, salida, log, cabecera,
                columnas, filtro, null, proyectar(nombres, columnas));
    }

    /**
     * Analiza un arreglo de archivos CSV en modo estadístico, y devuelve el resumen
     * global.
     * 
     * @param archivos Arreglo de archivos CSV a procesar.
     * @param salida   Archivo donde se guardará la salida.
     * @param log      Archivo donde se guardará el registro de operaciones.
     * @param consulta Consulta estadística a realizar.
     * @return Resumen global de la consulta estadística.
     * @throws IOException
     * @throws InterruptedException
     */
    public Estadigrafo analizar(File[] archivos, File salida, File log, Consulta consulta)
            throws IOException, InterruptedException {

        long inicio = System.nanoTime();
        String cabecera = leerCabecera(archivos);
        int total = Csv.separar(cabecera).length;
        validarIndice(consulta.indice, total);

        return ejecutarLote(inicio, archivos, salida, log, cabecera,
                null, null, consulta, null);
    }

    /**
     * Proyecta un arreglo de campos a un arreglo de columnas, devolviendo una
     * cadena CSV.
     * 
     * @param campos   Arreglo de campos a proyectar.
     * @param columnas Arreglo de números de columna a proyectar (1-based). Si es
     *                 null, se proyectan todos los campos.
     * @return Cadena CSV con los campos proyectados.
     */

    public static String proyectar(String[] campos, int[] columnas) {

        if (columnas == null) {
            return String.join(",", campos);
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < columnas.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(campos[columnas[i] - 1]);
        }
        return sb.toString();
    }

    /**
     * Valida un arreglo de números de columna (1-based) contra un total de
     * columnas.
     * 
     * @param columnas Arreglo de números de columna a validar.
     * @param total    Total de columnas disponibles.
     * @throws IllegalArgumentException Si algún número de columna está fuera de
     *                                  rango.
     */
    private void validarColumnas(int[] columnas, int total) {

        if (columnas == null) {
            return;
        }
        for (int c : columnas) {
            if (c < 1 || c > total) {
                throw new IllegalArgumentException(
                        "Columna fuera de rango: " + c);
            }
        }
    }

    /**
     * Valida un índice de columna (0-based) contra un total de columnas.
     * 
     * @param indice Índice de columna a validar.
     * @param total  Total de columnas disponibles.
     * @throws IllegalArgumentException Si el índice está fuera de rango.
     */
    private void validarIndice(int indice, int total) {

        if (indice < 0 || indice >= total) {
            throw new IllegalArgumentException(
                    "Columna fuera de rango: " + (indice + 1));
        }
    }

    /**
     * Lee la cabecera de un arreglo de archivos CSV, y valida que todos los
     * archivos existan y sean legibles.
     * 
     * @param archivos Arreglo de archivos CSV a procesar.
     * @return Cadena con la cabecera del primer archivo.
     * @throws IOException Si algún archivo no existe, no es legible, o la cabecera
     *                     está vacía.
     */
    private String leerCabecera(File[] archivos) throws IOException {

        if (archivos == null || archivos.length == 0) {
            throw new IOException("No hay fragmentos");
        }
        for (File archivo : archivos) {
            if (!archivo.isFile() || !archivo.canRead()) {
                throw new IOException("No se puede leer: " + archivo);
            }
        }

        String cabecera;
        try (BufferedReader lector = new BufferedReader(new FileReader(archivos[0]))) {
            cabecera = lector.readLine();
        }

        if (cabecera == null || cabecera.trim().isEmpty()) {
            throw new IOException("Falta la cabecera en " + archivos[0]);
        }
        return cabecera;
    }

    /**
     * Valida que los archivos de salida y log sean distintos y puedan ser creados.
     * 
     * @param salida Archivo de salida.
     * @param log    Archivo de log.
     * @throws IOException Si los archivos son iguales, ya existen, o no se pueden
     *                     crear.
     */
    private void validarDestinos(File salida, File log) throws IOException {

        if (salida.getCanonicalFile().equals(log.getCanonicalFile())
                || salida.exists() || log.exists()) {
            throw new IOException(
                    "Indica dos archivos nuevos y distintos para salida y log");
        }
        if (!salida.createNewFile() || !log.createNewFile()) {
            throw new IOException("No se pudieron crear los destinos");
        }
    }

    /**
     * Ejecuta un lote de archivos CSV, procesándolos en paralelo.
     * @param inicio Registro de tiempo de inicio en nanosegundos.
     * @param archivos Arreglo de archivos CSV a procesar.
     * @param salida Archivo donde se guardará la salida.
     * @param log Archivo donde se guardará el registro de operaciones.
     * @param cabecera Cabecera del CSV.
     * @param columnas Arreglo de números de columna a procesar.
     * @param filtro Filtro para aplicar en modo filtrado.
     * @param consulta Consulta estadística a realizar.
     * @param encabezado Cadena CSV con la cabecera proyectada, o null si no se requiere.
     * @return Resumen global de la consulta estadística, o null si no se realizó ninguna consulta.
     * @throws IOException Si ocurre un error de E/S durante el procesamiento.
     * @throws InterruptedException Si algún hilo es interrumpido mientras se espera a que terminen todos los Trabajadores.
     */
    private Estadigrafo ejecutarLote(long inicio, File[] archivos, File salida, File log,
            String cabecera, int[] columnas, Filtro filtro, Consulta consulta,
            String encabezado) throws IOException, InterruptedException {

        String[] nombres = Csv.separar(cabecera);
        Trabajador[] tareas = new Trabajador[archivos.length];

        Estadigrafo global = null;
        validarDestinos(salida, log);

        // Al salir del bloque se vacían y cierran ambos buffers, incluso si hubo error.
        try (BufferedWriter escritor = new BufferedWriter(new FileWriter(salida));
                BufferedWriter errores = new BufferedWriter(new FileWriter(log))) {

            ArchivoCompartido buffer = new ArchivoCompartido(escritor, errores);

            if (encabezado != null) {
                buffer.escribir(encabezado);
            }

            for (int i = 0; i < archivos.length; i++) {
                tareas[i] = new Trabajador(archivos[i], cabecera,
                        columnas, filtro, consulta, buffer);
            }

            ejecutar(tareas);

            for (Trabajador tarea : tareas) {
                if (tarea.fallo != null) {
                    throw tarea.fallo;
                }
            }

            if (consulta != null) {
                global = new Estadigrafo();
                for (Trabajador tarea : tareas) {
                    global.combinar(tarea.parcial);
                }
                consulta.escribir(global, tareas, buffer, nombres[consulta.indice]);
            }
        }

        long leidas = 0, aceptadas = 0, rechazadas = 0;
        for (Trabajador tarea : tareas) {
            leidas += tarea.leidas;
            aceptadas += tarea.aceptadas;
            rechazadas += tarea.errores;
        }

        double segundos = (System.nanoTime() - inicio) / 1E9;
        double lineasPorSegundo = segundos > 0 ? leidas / segundos : 0;

        System.out.printf("Fragmentos: %d | Leidas: %d | Aceptadas: %d | Errores: %d%n",
                archivos.length, leidas, aceptadas, rechazadas);
        System.out.printf("Tiempo: %.6f s | %.2f lineas/s%n", segundos, lineasPorSegundo);

        return global;
    }
}
