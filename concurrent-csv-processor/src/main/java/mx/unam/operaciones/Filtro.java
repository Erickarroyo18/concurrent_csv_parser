package mx.unam.operaciones;

import mx.unam.csv.Csv;

public class Filtro {

    private final int columna;
    private final String operador;
    private final String valor;
    private final boolean numerico;

    /**
     * Crea un filtro para filtrar datos según una columna, operador y valor.
     * 
     * @param columna  Índice de la columna a filtrar.
     * @param operador Operador de comparación.
     * @param valor    Valor contra el cual se compara.
     */
    public Filtro(int columna, String operador, String valor) {
        this.columna = columna;
        this.operador = operador;

        this.numerico = !estaEntreComillas(valor)
                && esNumero(valor);

        this.valor = quitarComillas(valor);

        if (!numerico &&
                !operador.equals("=") &&
                !operador.equals("!=")) {

            throw new IllegalArgumentException(
                    "Operador incorrecto para texto");
        }
    }

    /**
     * Aplica el filtro a un conjunto de datos.
     * 
     * @param datos Arreglo de cadenas que representan los valores de una fila.
     * @return true si la fila cumple con el filtro, false en caso contrario.
     */
    public boolean opera(String[] datos) {
        if (columna < 0 || columna >= datos.length) {
            return false;
        }

        String dato = Csv.valor(datos[columna]);

        if (numerico) {

            double a = Csv.numero(dato);
            double b = Csv.numero(valor);
            switch (operador) {

                case "=":
                    return a == b;

                case "!=":
                    return a != b;

                case "<":
                    return a < b;

                case ">":
                    return a > b;

                case "<=":
                    return a <= b;

                case ">=":
                    return a >= b;

                default:
                    return false;
            }
        }

        switch (operador) {

            case "=":
                return dato.equals(valor);

            case "!=":
                return !dato.equals(valor);

            default:
                return false;
        }
    }

    /**
     * Verifica si un valor es un número válido.
     * 
     * @param dato Valor a verificar.
     * @return true si el valor es un número válido, false en caso contrario.
     */
    private boolean esNumero(String dato) {
        try {
            return Double.isFinite(
                    Double.parseDouble(dato));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Verifica si un valor está entre comillas.
     * 
     * @param dato Valor a verificar.
     * @return true si el valor está entre comillas, false en caso contrario.
     */
    private boolean estaEntreComillas(String dato) {
        return dato.length() >= 2 &&
                ((dato.startsWith("\"") && dato.endsWith("\""))
                        || (dato.startsWith("'") && dato.endsWith("'")));
    }

    /**
     * Quita las comillas de un valor si está entre comillas.
     * 
     * @param dato Valor del cual quitar comillas.
     * @return El valor sin comillas si estaba entre comillas, el valor original en
     *         caso contrario.
     */
    private String quitarComillas(String dato) {
        if (estaEntreComillas(dato)) {
            return dato.substring(1, dato.length() - 1);
        }
        return dato;
    }
}