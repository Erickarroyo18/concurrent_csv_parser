package mx.unam.operaciones;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import mx.unam.controladores.Validaciones;

public class Estadigrafo {

    private long n;
    private double min, max, promedio, m2;
    private double suma;
    private final HashMap<Double, Long> frecuencias = new HashMap<>();
    private double[] datos = new double[0];
    private boolean guardaValores; // true si datos contiene los valores
    private boolean ordenado; // true si datos[0..n-1] está ordenado

    /**
     * Agrega un valor al resumen estadístico.
     * 
     * @param x         El valor a agregar.
     * @param operacion La operación a realizar.
     */
    public void agregar(double x, String operacion) {
        if (operacion.equals("frecuencias")) {
            sumarFrecuencia(x, 1);
        } else if (requiereOrden(operacion)) {
            // Si ya hay registros sin valores guardados, los datos quedarían incompletos.
            if (n > 0 && !guardaValores) {
                throw new IllegalStateException(
                        "No se pueden guardar valores en un resumen que ya tiene registros sin valores.");
            }
            guardaValores = true;
            ordenado = false;
            if (n >= datos.length) {
                double[] nuevos = new double[datos.length + datos.length / 2 + 64];
                System.arraycopy(datos, 0, nuevos, 0, datos.length);
                datos = nuevos;
            }
            datos[(int) n] = x;
        }
        suma += x;
        if (n == 0 || x < min)
            min = x;
        if (n == 0 || x > max)
            max = x;
        n++;
        // Welford. M2 acumula las desviaciones cuadráticas respecto a la media.
        double diferencia = x - promedio;
        promedio += diferencia / n;
        m2 += diferencia * (x - promedio);
    }

    /**
     * Suma la frecuencia de un valor en la tabla de frecuencias.
     * 
     * @param valor    El valor para el cual sumar la frecuencia.
     * @param cantidad La cantidad a sumar.
     */
    private void sumarFrecuencia(double valor, long cantidad) {
        Long anterior = frecuencias.get(valor);
        if (anterior == null) {
            frecuencias.put(valor, cantidad);
        } else {
            frecuencias.put(valor, anterior + cantidad);
        }
    }

    /**
     * Combina otro resumen estadístico con este, actualizando los valores
     * acumulados.
     * 
     * @param otro El otro resumen estadístico a combinar.
     */
    public void combinar(Estadigrafo otro) {
        if (otro.n == 0)
            return;

        long total = n + otro.n;

        // Los valores solo se conservan si ambos resúmenes los tienen.
        boolean valores = (n == 0)
                ? otro.guardaValores
                : (guardaValores && otro.guardaValores);

        if (valores) {
            if (datos.length < total) {
                datos = Arrays.copyOf(datos, (int) total);
            }
            System.arraycopy(otro.datos, 0, datos, (int) n, (int) otro.n);
        } else {
            datos = new double[0];
        }
        guardaValores = valores;
        ordenado = false;

        suma += otro.suma;

        if (n == 0 || otro.min < min)
            min = otro.min;
        if (n == 0 || otro.max > max)
            max = otro.max;
        double diferencia = otro.promedio - promedio;
        if (n == 0) {
            promedio = otro.promedio;
            m2 = otro.m2;
        } else {
            m2 += otro.m2 + diferencia * diferencia * n * otro.n / total;
            promedio += diferencia * ((double) otro.n / total);
        }
        n = total;
        for (Map.Entry<Double, Long> par : otro.frecuencias.entrySet()) {
            sumarFrecuencia(par.getKey(), par.getValue());
        }
    }

    // GETTERS
    public long cantidad() {
        return n;
    }

    public double minimo() {
        return min;
    }

    public double maximo() {
        return max;
    }

    public double media() {
        return promedio;
    }

    public double varianza() {
        return m2 / n;
    }

    public double desviacionEstandar() {
        return Math.sqrt(varianza());
    }

    public HashMap<Double, Long> tablaFrecuencias() {
        return frecuencias;
    }

    public double suma() {
        return suma;
    }

    // GETTERS PARA EL MENU

    public long getRegistrosProcesados() {
        return n;
    }

    public double getSuma() {
        return suma;
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getMedia() {
        return promedio;
    }

    public double getVarianza() {
        return varianza();
    }

    public double getDesviacionEstandar() {
        return desviacionEstandar();
    }

    /**
     * Calcula el percentil p de los datos almacenados en el objeto Estadigrafo.
     * 
     * @param p El percentil a calcular (0 <= p <= 100).
     * @return El valor del percentil p.
     * @throws IllegalArgumentException Si p no está en el rango [0, 100].
     * @throws IllegalStateException    Si no hay datos almacenados o si los valores
     *                                  no fueron guardados.
     */
    public double getPercentil(double p) {
        Validaciones.percentil(p);
        asegurarOrdenado();
        double posicion = p / 100 * (n - 1);
        int inferior = (int) posicion;
        int superior = (int) Math.ceil(posicion);
        return interpolar(datos[inferior], datos[superior], posicion);
    }

    public double getMediana() {
        return getPercentil(50);
    }

    /**
     * Calcula el cuartil q de los datos almacenados en el objeto Estadigrafo.
     * 
     * @param q El cuartil a calcular (1, 2 o 3).
     * @return El valor del cuartil q.
     * @throws IllegalArgumentException Si q no es 1, 2 o 3
     */
    public double getCuartil(int q) {
        if (q < 1 || q > 3) {
            throw new IllegalArgumentException("El cuartil debe ser 1, 2 o 3.");
        }
        return getPercentil(25 * q);
    }

    /**
     * Asegura que los datos estén ordenados antes de realizar operaciones que
     * requieren orden.
     * 
     * @throws IllegalStateException Si no hay datos almacenados o si los valores no
     *                               fueron
     */
    private void asegurarOrdenado() {
        if (n == 0) {
            throw new IllegalStateException("No existen datos.");
        }
        if (!guardaValores) {
            throw new IllegalStateException(
                    "Los valores no fueron guardados; use una operacion con orden.");
        }
        if (!ordenado) {
            ordenarLocal();
        }
    }

    /**
     * Determina si una operación requiere que los datos estén ordenados.
     * 
     * @param op La operación a verificar.
     * @return true si la operación requiere orden, false en caso contrario.
     */
    public static boolean requiereOrden(String op) {
        return op.equals("resumenOrden") || op.equals("ordenar") || op.equals("mediana")
                || op.equals("cuartiles") || op.equals("percentil");
    }

    /**
     * Ordena los datos almacenados en el objeto Estadigrafo utilizando el algoritmo
     * de ordenamiento por mezcla (merge sort).
     * Este método modifica el arreglo de datos interno y establece la bandera de
     * ordenado en true.
     * 
     * @throws IllegalStateException Si no hay datos almacenados o si los valores no
     *                               fueron
     */
    public void ordenarLocal() {
        mergeSort(datos, new double[(int) n], 0, (int) n - 1);
        ordenado = true;
    }

    /**
     * Calcula el valor interpolado entre dos valores dados en una posición
     * específica.
     * 
     * @param posicion La posición en la que se desea interpolar.
     * @return El valor interpolado.
     */
    public double valor(int posicion) {
        return datos[posicion];
    }

    /**
     * Ordena un arreglo de números utilizando el algoritmo de ordenamiento por
     * mezcla (merge sort).
     * 
     * @param a        El arreglo a ordenar.
     * @param auxiliar Un arreglo auxiliar para la mezcla.
     * @param inicio   El índice de inicio del subarreglo a ordenar.
     * @param fin      El índice de fin del subarreglo a ordenar.
     */
    private void mergeSort(double[] a, double[] auxiliar, int inicio, int fin) {
        if (inicio >= fin)
            return;
        int medio = inicio + (fin - inicio) / 2;
        mergeSort(a, auxiliar, inicio, medio);
        mergeSort(a, auxiliar, medio + 1, fin);
        merge(a, auxiliar, inicio, medio, fin);
    }

    /**
     * Mezcla dos subarreglos ordenados en un solo arreglo ordenado.
     * 
     * @param a        El arreglo principal.
     * @param auxiliar Un arreglo auxiliar para la mezcla.
     * @param inicio   El índice de inicio del subarreglo a ordenar.
     * @param medio    El índice del elemento central del subarreglo.
     * @param fin      El índice de fin del subarreglo a ordenar.
     */
    private void merge(double[] a, double[] auxiliar, int inicio, int medio, int fin) {
        int i = inicio;
        int j = medio + 1;
        for (int k = inicio; k <= fin; k++) {
            if (j > fin || (i <= medio && a[i] <= a[j])) {
                auxiliar[k] = a[i];
                i++;
            } else {
                auxiliar[k] = a[j];
                j++;
            }
        }
        for (int k = inicio; k <= fin; k++) {
            a[k] = auxiliar[k];
        }
    }

    /**
     * Resume los valores dados según la operación especificada.
     * 
     * @param valores Los valores a resumir.
     * @param op      La operación a realizar.
     * @return El estadígrafo resultante.
     */
    private Estadigrafo resumir(double[] valores, String op) {
        Validaciones.arreglo(valores);
        Estadigrafo resultado = new Estadigrafo();
        for (double x : valores)
            resultado.agregar(x, op);
        return resultado;
    }

    // RESUMENES DE OPERACIONES ESTADISTICAS
    public double maximo(double[] a) {
        return resumir(a, "maximo").maximo();
    }

    public double minimo(double[] a) {
        return resumir(a, "minimo").minimo();
    }

    public double media(double[] a) {
        return resumir(a, "media").media();
    }

    public double varianza(double[] a) {
        return resumir(a, "varianza").varianza();
    }

    public double desviacionEstandar(double[] a) {
        return Math.sqrt(varianza(a));
    }

    /**
     * Calcula la tabla de frecuencias de los valores dados.
     * 
     * @param a Los valores para los cuales calcular la tabla de frecuencias.
     * @return Un HashMap que representa la tabla de frecuencias, donde las claves
     *         son los valores y los valores son las frecuencias correspondientes.
     */
    public HashMap<Double, Long> tablaFrecuencias(double[] a) {
        return resumir(a, "frecuencias").tablaFrecuencias();
    }

    /**
     * Ordena los valores dados.
     * 
     * @param a Los valores a ordenar.
     * @return Un arreglo con los valores ordenados.
     */
    public double[] ordenamiento(double[] a) {
        Validaciones.arreglo(a);
        double[] copia = a.clone();
        mergeSort(copia, new double[a.length], 0, a.length - 1);
        return copia;
    }

    /**
     * Calcula los percentiles de los valores dados según los porcentajes
     * especificados.
     * 
     * @param a           Los valores para los cuales calcular los percentiles.
     * @param porcentajes Los porcentajes de los percentiles a calcular (0 <=
     *                    porcentaje <= 100).
     * @return Un arreglo con los valores de los percentiles correspondientes a los
     *         porcentajes especificados.
     * @throws IllegalArgumentException Si algún porcentaje no está en el rango [0,
     */
    public double[] percentiles(double[] a, double[] porcentajes) {
        double[] ordenados = ordenamiento(a);
        double[] resultado = new double[porcentajes.length];
        for (int i = 0; i < porcentajes.length; i++) {
            double p = porcentajes[i];
            Validaciones.percentil(p);
            double posicion = p / 100 * (a.length - 1);
            int inferior = (int) posicion;
            int superior = (int) Math.ceil(posicion);
            resultado[i] = interpolar(ordenados[inferior], ordenados[superior], posicion);
        }
        return resultado;
    }

    /**
     * Calcula el valor interpolado entre dos valores dados en una posición
     * específica.
     * 
     * @param a        El primer valor.
     * @param b        El segundo valor.
     * @param posicion La posición en la que se desea interpolar.
     * @return El valor interpolado.
     */
    public static double interpolar(double a, double b, double posicion) {
        double fraccion = posicion - Math.floor(posicion);
        return a * (1 - fraccion) + b * fraccion;
    }

    /**
     * Calcula el percentil p de un arreglo de valores.
     * 
     * @param a El arreglo de valores.
     * @param p El percentil a calcular (0 <= p <= 100).
     * @return El valor del percentil p.
     * @throws IllegalArgumentException Si p no está en el rango [0, 100].
     */
    public double percentil(double[] a, double p) {
        return percentiles(a, new double[] { p })[0];
    }

    /**
     * Calcula la mediana de un arreglo de valores.
     * 
     * @param a El arreglo de valores.
     * @return El valor de la mediana.
     * @throws IllegalArgumentException Si el arreglo está vacío.
     */
    public double mediana(double[] a) {
        return percentil(a, 50);
    }

    /**
     * Calcula los cuartiles de un arreglo de valores.
     * 
     * @param a El arreglo de valores.
     * @return Un arreglo con los valores de los cuartiles (Q1, Q2, Q3).
     */
    public double[] cuartiles(double[] a) {
        return percentiles(a, new double[] { 25, 50, 75 });
    }
}