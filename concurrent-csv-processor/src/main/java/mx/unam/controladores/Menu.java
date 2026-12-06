package mx.unam.controladores;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mx.unam.operaciones.Estadigrafo;
import mx.unam.operaciones.Filtro;

public class Menu {

    // Formato del criterio: colN operador valor
    private static final Pattern PATRON_CRITERIO = Pattern.compile(
            "^col(\\d+)\\s*(<=|>=|!=|=|<|>)\\s*(.+)$");

    private final Scanner scanner;

    /** Se lanza cuando la entrada estándar se cierra (EOF o Ctrl+D) y no hay más respuestas. */
    public static class EntradaTerminadaException extends RuntimeException {
        public EntradaTerminadaException() {
            super("Entrada estándar cerrada");
        }
    }

    private String leerLinea() {
        if (!scanner.hasNextLine()) {
            throw new EntradaTerminadaException();
        }
        return scanner.nextLine();
    }

    public Menu() {
        this.scanner = new Scanner(System.in);
    }

    /**
     * Solicita al usuario la ruta de un archivo CSV o una carpeta que contenga
     * archivos CSV.
     * 
     * @return Arreglo de archivos CSV encontrados, o null si el usuario desea
     *         salir.
     */
    public File[] seleccionarEntradas() {

        while (true) {

            if (!confirmar("¿Desea especificar la ruta del dataset o carpeta de CSV?")) {
                return null;
            }

            System.out.print(">> Ruta: ");
            String ruta = leerLinea().trim();

            File[] archivos = buscarCsv(new File(ruta));

            if (archivos != null) {
                return archivos;
            }

            System.out.println("ERROR: Ruta invalida. Indique un archivo .csv "
                    + "o una carpeta que contenga archivos .csv.");
        }
    }

    /**
     * Busca archivos CSV legibles en la ruta especificada.
     * 
     * @param entrada Archivo o carpeta a buscar.
     * @return Arreglo de archivos CSV encontrados, o null si no se encontraron.
     */
    private File[] buscarCsv(File entrada) {

        if (entrada.isFile()) {
            return esCsvLegible(entrada) ? new File[] { entrada } : null;
        }

        if (entrada.isDirectory()) {

            File[] hallados = entrada.listFiles(this::esCsvLegible);

            if (hallados != null && hallados.length > 0) {
                Arrays.sort(hallados);
                System.out.println("Archivos CSV encontrados: " + hallados.length);
                return hallados;
            }
        }

        return null;
    }

    /**
     * Valida que el archivo de salida y log sean distintos y puedan ser creados.
     * 
     * @param archivo Archivo a validar.
     * @return true si el archivo es legible y tiene extensión .csv, false en caso
     *         contrario.
     */
    private boolean esCsvLegible(File archivo) {
        return archivo.isFile() && archivo.canRead() && archivo.getName().toLowerCase().endsWith(".csv");
        // return Validaciones.archivo(archivo) &&
        // archivo.getName().toLowerCase().endsWith(".csv");
    }

    /**
     * Muestra la configuración actual.
     * 
     * @param archivos Arreglo de archivos CSV.
     * @param columnas Número de columnas.
     * @param nucleos  Número de núcleos.
     * @param hilos    Número de hilos.
     */
    public void mostrarConfiguracion(
            File[] archivos,
            int columnas,
            int nucleos,
            int hilos) {

        System.out.println("\n===== CONFIGURACION =====");
        System.out.println("Archivos CSV: " + archivos.length);
        System.out.println("Columnas: " + columnas);
        System.out.println("Nucleos: " + nucleos);
        System.out.println("Hilos: " + hilos);
    }

    /**
     * Solicita al usuario el tipo de consulta a realizar.
     * 
     * @return 0 para salir, 1 para búsqueda de registros, 2 para cálculo de
     *         estadísticas.
     */

    public int solicitarTipoConsulta() {

        while (true) {

            System.out.println("\n===== MENU DE CONSULTAS =====");
            System.out.println("1. Busqueda de registros");
            System.out.println("2. Calculo de estadisticas");
            System.out.println("0. Salir");

            System.out.print(">> Opcion: ");

            String entrada = leerLinea().trim();

            switch (entrada) {
                case "0":
                    return 0;
                case "1":
                    return 1;
                case "2":
                    return 2;
                default:
                    System.out.println("Opcion incorrecta.");
            }
        }
    }

    /**
     * Solicita el multiplicador k: el archivo se divide en k * núcleos fragmentos.
     *
     * @return k entero positivo; 1 si el usuario solo presiona Enter.
     */
    public int solicitarMultiplicador() {

        while (true) {

            System.out.print(">> Fragmentos por nucleo, k [1]: ");

            String entrada = leerLinea().trim();

            if (entrada.isEmpty()) {
                return 1;
            }

            try {
                int k = Integer.parseInt(entrada);
                if (k >= 1 && k <= 1000) {
                    return k;
                }
            } catch (NumberFormatException e) {
                // Se repite la pregunta.
            }

            System.out.println("Ingrese un entero entre 1 y 1000.");
        }
    }

    /**
     * Solicita al usuario una confirmación de sí o no.
     * 
     * @param mensaje Mensaje a mostrar al usuario.
     * @return true si el usuario responde "s", false si responde "n".
     */
    public boolean confirmar(String mensaje) {

        while (true) {

            System.out.print(mensaje + " [s/n]: ");

            String respuesta = leerLinea().trim().toLowerCase();

            if (respuesta.equals("s")) {
                return true;
            }

            if (respuesta.equals("n")) {
                return false;
            }

            System.out.println("Ingrese s o n.");
        }
    }

    /**
     * Solicita al usuario las columnas de interés.
     * 
     * @param cantidadColumnas Número total de columnas.
     * @return Arreglo con los números de las columnas seleccionadas.
     */
    public int[] solicitarColumnas(int cantidadColumnas) {

        while (true) {

            System.out.print(">> Columnas de interes: ");

            String entrada = leerLinea().trim();

            if (entrada.equals("*")) {

                int[] columnas = new int[cantidadColumnas];

                for (int i = 0; i < cantidadColumnas; i++) {
                    columnas[i] = i + 1;
                }

                return columnas;
            }

            try {

                return validarColumnas(
                        entrada, cantidadColumnas);

            } catch (IllegalArgumentException e) {

                System.out.println("ERROR: " + e.getMessage());
            }
        }
    }

    /**
     * Valida que las columnas ingresadas por el usuario sean válidas y no estén
     * repetidas.
     * 
     * @param entrada          Cadena de texto con los números de columna separados
     *                         por comas.
     * @param cantidadColumnas Número total de columnas disponibles.
     * @return Arreglo de enteros con los números de columna validados.
     * @throws IllegalArgumentException Si alguna columna está fuera de rango o
     *                                  repetida.
     */
    private int[] validarColumnas(
            String entrada,
            int cantidadColumnas) {

        String[] campos = entrada.split(",", -1);

        int[] columnas = new int[campos.length];

        Set<Integer> seleccionadas = new HashSet<>();

        for (int i = 0; i < campos.length; i++) {

            int columna;

            try {

                columna = Integer.parseInt(campos[i].trim());

            } catch (NumberFormatException e) {

                throw new IllegalArgumentException(
                        "Ingrese numeros separados por comas o *.");
            }

            if (columna < 1 || columna > cantidadColumnas) {

                throw new IllegalArgumentException(
                        "Las columnas validas van de 1 a "
                                + cantidadColumnas);
            }

            if (!seleccionadas.add(columna)) {

                throw new IllegalArgumentException(
                        "La columna " + columna + " esta repetida.");
            }

            columnas[i] = columna;
        }

        return columnas;
    }

    /**
     * Solicita al usuario el número de hilos a utilizar.
     * 
     * @param columnasInteres Arreglo con los números de las columnas seleccionadas.
     * @return Número de hilos a utilizar.
     */
    public Filtro solicitarFiltro(int[] columnasInteres) {

        while (true) {

            System.out.print(">> Criterio de busqueda: ");

            String criterio = leerLinea().trim();

            // Sin criterio se procesan todos los registros.
            if (criterio.isEmpty()) {
                return null;
            }

            try {
                return crearFiltro(criterio, columnasInteres);

            } catch (IllegalArgumentException e) {
                System.out.println("ERROR: " + e.getMessage());
            }
        }
    }

    /**
     * Crea un filtro basado en el criterio ingresado por el usuario.
     * 
     * @param criterio        Criterio de búsqueda.
     * @param columnasInteres Arreglo con los números de las columnas seleccionadas.
     * @return Filtro creado.
     */
    private Filtro crearFiltro(String criterio, int[] columnasInteres) {

        Matcher matcher = PATRON_CRITERIO.matcher(criterio);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "Formato incorrecto. Ejemplo: col1 <= 18");
        }

        String operador = matcher.group(2);
        String valor = matcher.group(3).trim();

        int numeroColumna;

        try {
            // colN se refiere a la N-esima columna de interes.
            numeroColumna = Integer.parseInt(matcher.group(1));

        } catch (NumberFormatException e) {
            numeroColumna = -1; // Fuera de rango.
        }

        if (numeroColumna < 1 || numeroColumna > columnasInteres.length) {
            throw new IllegalArgumentException(
                    "Las columnas del criterio van de col1 a col"
                            + columnasInteres.length);
        }

        if (valor.isEmpty()) {
            throw new IllegalArgumentException("Falta el valor del criterio.");
        }

        // Traduce colN a su indice real en la fila del CSV (base 0).
        int indiceCsv = columnasInteres[numeroColumna - 1] - 1;

        // El constructor de Filtro valida operador y tipo de dato.
        return new Filtro(indiceCsv, operador, valor);
    }

    /**
     * Solicita al usuario el número de hilos a utilizar.
     * 
     * @param columnasInteres Arreglo con los números de las columnas seleccionadas.
     * @return Número de hilos a utilizar.
     */
    public int solicitarColumnaMetrica(int[] columnasInteres) {

        while (true) {

            System.out.print(">> Columna para estadisticas: ");

            try {

                int columna = Integer.parseInt(
                        leerLinea().trim());

                if (columna >= 1
                        && columna <= columnasInteres.length) {

                    // Indice original del arreglo Java.
                    return columnasInteres[columna - 1] - 1;
                }

            } catch (NumberFormatException e) {
                // Solicitar nuevamente.
            }

            System.out.println(
                    "Seleccione una columna entre 1 y "
                            + columnasInteres.length);
        }
    }

    /**
     * Solicita al usuario si desea calcular métricas de orden.
     * 
     * @return true si el usuario desea calcular métricas de orden, false en caso
     *         contrario.
     */
    public boolean solicitarMetricasDeOrden() {

        return confirmar(
                "¿Calcular mediana, cuartiles y percentiles?");
    }

    /**
     * Solicita al usuario un percentil específico a calcular.
     * 
     * @return El percentil ingresado por el usuario, un valor entre 0 y 100.
     */
    public double solicitarPercentil() {

        while (true) {

            System.out.print(">> Percentil deseado [0-100]: ");

            try {

                double p = Double.parseDouble(
                        leerLinea().trim());

                if (Double.isFinite(p) && p >= 0 && p <= 100) {
                    return p;
                }

            } catch (NumberFormatException e) {
                // Solicitar nuevamente.
            }

            System.out.println("Percentil incorrecto.");
        }
    }

    /**
     * Muestra las estadísticas calculadas en la consola.
     * 
     * @param global         Estadigrafo global que contiene los resultados de todos
     *                       los fragmentos.
     * @param guardarValores Indica si se deben mostrar los valores de mediana,
     *                       cuartiles y percentiles.
     */
    public void mostrarEstadisticas(
            Estadigrafo global,
            boolean guardarValores) {

        System.out.println("\n===== RESULTADOS =====");

        System.out.println("Registros: "
                + global.getRegistrosProcesados());

        if (global.getRegistrosProcesados() == 0) {

            System.out.println("No existen datos validos.");
            return;
        }

        System.out.println("Suma: " + global.suma());
        System.out.println("Cantidad: " + global.cantidad());
        System.out.println("Minimo: " + global.minimo());
        System.out.println("Maximo: " + global.maximo());
        System.out.println("Media: " + global.media());
        System.out.println("Varianza: " + global.varianza());

        System.out.println("Desviacion estandar: "
                + global.desviacionEstandar());

        if (guardarValores) {

            // System.out.println("Mediana: " + global.getMediana());
            System.out.println("Q1: " + global.getCuartil(1));
            System.out.println("Q2: " + global.getCuartil(2));
            System.out.println("Q3: " + global.getCuartil(3));

            while (confirmar("¿Consultar un percentil especifico?")) {

                double p = solicitarPercentil();

                System.out.println(
                        "Percentil " + p + ": "
                                + global.getPercentil(p));
            }
        }
    }

    /**
     * Muestra el tiempo de procesamiento en segundos.
     * 
     * @param segundos Tiempo de procesamiento en segundos.
     */
    public void mostrarTiempo(double segundos) {

        System.out.printf(
                "Tiempo de procesamiento: %.4f segundos%n",
                segundos);
    }

    /**
     * Muestra la ruta del archivo de salida.
     * 
     * @param ruta Ruta del archivo de salida.
     */
    public void mostrarArchivoSalida(String ruta) {

        System.out.println("Archivo de resultados: " + ruta);
    }
}
