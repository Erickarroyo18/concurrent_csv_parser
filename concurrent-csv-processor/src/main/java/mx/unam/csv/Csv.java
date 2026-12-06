package mx.unam.csv;

import java.util.LinkedList;

public class Csv {

    /**
     * Separa una línea CSV en campos, respetando comillas y comas.
     * 
     * @param linea Línea CSV a separar
     * @return Arreglo de campos separados
     * @throws IllegalArgumentException Si la línea no es un CSV válido
     */
    public static String[] separar(String linea) {// Conservamos las comillas originales para que la salida siga siendo
                                                  // CSV.
        if (linea.indexOf('"') == -1) {
            return linea.split(",", -1); // Conserva también el último campo vacío.
        }

        LinkedList<String> campos = new LinkedList<>();
        int inicio = 0;
        boolean entreComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"') {
                if (entreComillas) {
                    if (i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                        i++; // Comilla escapada.
                    } else {
                        entreComillas = false;
                        if (i + 1 < linea.length() && linea.charAt(i + 1) != ',') {
                            throw new IllegalArgumentException("Texto después de comillas");
                        }
                    }
                } else if (i == inicio) {
                    entreComillas = true;
                } else {
                    throw new IllegalArgumentException("Comilla fuera de lugar");
                }
            } else if (c == ',' && !entreComillas) {
                campos.add(linea.substring(inicio, i));
                inicio = i + 1;
            }
        }
        if (entreComillas) {
            throw new IllegalArgumentException("Comillas sin cerrar");
        }
        campos.add(linea.substring(inicio));
        return campos.toArray(new String[campos.size()]);
    }

    /**
     * Quita las comillas de un campo CSV si están presentes.
     * 
     * @param campo Campo CSV del cual quitar comillas.
     * @return El valor sin comillas si estaba entre comillas, el valor original en
     *         caso contrario.
     */
    public static String valor(String campo) {
        if (campo.startsWith("\"")) {
            return campo.substring(1, campo.length() - 1).replace("\"\"", "\"");
        }
        return campo;
    }

    /**
     * Convierte un texto a número, validando que sea finito.
     * 
     * @param texto Texto a convertir a número.
     * @return El valor numérico correspondiente al texto.
     * @throws IllegalArgumentException Si el texto no es un número finito.
     */
    public static double numero(String texto) {
        double valor = Double.parseDouble(texto);
        if (!Double.isFinite(valor)) {
            throw new IllegalArgumentException("Número no finito");
        }
        return valor;
    }
}
