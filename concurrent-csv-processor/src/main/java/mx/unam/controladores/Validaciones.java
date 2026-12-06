package mx.unam.controladores;

public final class Validaciones {
    private Validaciones() {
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
