package mx.unam.controladores;

import java.io.File;
import java.io.IOException;

public final class Validaciones {
    private Validaciones() {
    }

    /**
     * Valida que el archivo de entrada sea valido
     * 
     * @param archivo Archivo a verificar
     * @throws IOException Si el objeto no es un archivo no puede leerse
     */
    public static void archivo(File archivo) throws IOException {
        if (archivo == null || !archivo.isFile() || !archivo.canRead())
            throw new IOException("No se puede leer " + archivo);
    }

    /**
     * Valida que el rango lectura de entrada sea valido
     * 
     * @param long inicio limite inferior del rango
     * @param long fin limite superior del rango
     * @throws IllegalArgumentException Si el rango es invalido
     */

    public static void rango(long inicio, long fin) {
        if (inicio < 1 || fin < inicio)
            throw new IllegalArgumentException("Rango inválido: " + inicio + " a " + fin);
    }

    /**
     * Verifica que la columna solicitada este dentro del numero de columnas
     * disponibles
     * Las columnas del usuario comienzan en 1 y las del arreglo en 0.
     * 
     * @param long columna cantidad total de columnas
     * @param long total cantidad total de columnass disponibles
     * @return Indice de la columna dentro del arrego
     * @throws IllegalArgumentException si la columna se encuentra del rango
     *                                  permitido
     */

    public static int indice(int columna, int total) {
        if (columna < 1 || columna > total)
            throw new IllegalArgumentException("Columna fuera de rango: " + columna);
        return columna - 1;
    }

    /**
     * Verifica que un csv contenga la cantidad esperada de campos de acuerdo con la
     * cabecera del archivo
     * 
     * @param String[] campos Arreglo no nulo que contiene los campos
     * @param int      total cantidad esperada de columas
     * @throws IllegalArgumentException Si la cantidad de campos es diferente a la
     *                                  esperada
     * 
     */
    public static void registro(String[] campos, int total) {
        if (campos.length != total)
            throw new IllegalArgumentException("Se esperaban " + total + " columnas y llegaron " + campos.length);
    }

    /**
     * Valida que el arreglo
     * 
     * @param double[] datos Arreglo numerico
     * @throws IllegalArgumentException Si el arreglo no tiene elementos
     * 
     */
    public static void arreglo(double[] datos) {
        if (datos == null || datos.length == 0)
            throw new IllegalArgumentException("Faltan datos");

    }

    /**
     * Valida que el percentil se encuentre en el rango de 0 a 100
     * 
     * @param p percentil a validar
     */
    public static void percentil(double p) {
        if (p < 0 || p > 100)
            throw new IllegalArgumentException("Percentil fuera de 0 a 100");
    }

}
