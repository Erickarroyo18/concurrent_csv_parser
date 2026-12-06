package mx.unam.controladores;
import java.io.IOException;
import java.util.Map;

import mx.unam.buffer.ArchivoCompartido;
import mx.unam.manejadorTrabajador.Trabajador;
import mx.unam.operaciones.Estadigrafo;

// Consulta estadística sobre una columna numérica del CSV original.
public class Consulta {
    public final String nombre;
    public final int indice;
    private final double p;

    /**
     * Crea una consulta estadística sobre una columna numérica del CSV original.
     * @param nombre nombre de la consulta estaditisca
     * @param columna número de columna (1-indexado) sobre la cual se realizará la consulta
     * @param p valor de percentil (solo se utiliza si la consulta es "percentil")
     * @throws IllegalArgumentException si el nombre de la consulta no es válido o si el
     */
    public Consulta(String nombre, int columna, double p) {
        switch (nombre) {
            case "resumen": case "resumenOrden": case "suma":
            case "maximo": case "minimo": case "media": case "varianza":
            case "desviacion": case "frecuencias": case "ordenar":
            case "mediana": case "cuartiles": case "conteo": break;
            case "percentil": Validaciones.percentil(p); break;
            default: throw new IllegalArgumentException("Operación desconocida: " + nombre);
        }
        this.nombre = nombre;
        this.indice = columna - 1;
        this.p = p;
    }

    /**
     * Escribe el resultado de la consulta estadística en el archivo de salida.
     * @param global Estadigrafo global que contiene los resultados de todos los fragmentos.
     * @param tareas Arreglo de Trabajadores que procesaron los fragmentos.
     * @param salida Archivo de salida donde se escribirán los resultados.
     * @param columna Nombre de la columna sobre la cual se realiza la consulta.
     * @throws IOException Si ocurre un error al escribir en el archivo de salida.
     */
    public void escribir(Estadigrafo global, Trabajador[] tareas, ArchivoCompartido salida, String columna) throws IOException {
        long n = global.cantidad();
        if (nombre.equals("ordenar")) {
            salida.escribir(columna);
            mezclar(tareas, salida, n, new double[0]);
            return;
        }
        if (nombre.equals("frecuencias")) {
            salida.escribir(columna + ",frecuencia");
            for (Map.Entry<Double, Long> par : global.tablaFrecuencias().entrySet()) {
                salida.escribir(par.getKey() + "," + par.getValue());
            }
            return;
        }
        salida.escribir("operacion,columna,resultado");
        if (nombre.equals("conteo")) {
            salida.escribir("conteo," + columna + "," + n);
        } else if (n == 0) {
            salida.escribir(nombre + "," + columna + ",sin datos");
        } else if (nombre.equals("resumen") || nombre.equals("resumenOrden")) {
            salida.escribir("conteo," + columna + "," + n);
            salida.escribir("suma," + columna + "," + global.suma());
            salida.escribir("minimo," + columna + "," + global.minimo());
            salida.escribir("maximo," + columna + "," + global.maximo());
            salida.escribir("media," + columna + "," + global.media());
            salida.escribir("varianza," + columna + "," + global.varianza());
            salida.escribir("desviacion," + columna + "," + global.desviacionEstandar());
            if (nombre.equals("resumenOrden")) {
                double[] q = mezclar(tareas, salida, n, new double[]{25, 50, 75});
                salida.escribir("mediana," + columna + "," + q[1]);
                escribirCuartiles(salida, columna, q);
            }
        } else if (nombre.equals("cuartiles")) {
            double[] valores = mezclar(tareas, salida, n, new double[]{25, 50, 75});
            escribirCuartiles(salida, columna, valores);
        } else if (nombre.equals("mediana") || nombre.equals("percentil")) {
            double porcentaje = nombre.equals("mediana") ? 50 : p;
            double[] valores = mezclar(tareas, salida, n, new double[]{porcentaje});
            String etiqueta = nombre.equals("mediana") ? "mediana" : "P" + p;
            salida.escribir(etiqueta + "," + columna + "," + valores[0]);
        } else {
            salida.escribir(nombre + "," + columna + "," + resultado(global));
        }
    }

    /**
     * Escribe los cuartiles en el archivo de salida.
     * @param salida Archivo de salida donde se escribirán los resultados.
     * @param columna Nombre de la columna sobre la cual se realiza la consulta.
     * @param q Arreglo con los valores de los cuartiles.
     * @throws IOException Si ocurre un error al escribir en el archivo de salida.
     */
    private void escribirCuartiles(ArchivoCompartido salida, String columna, double[] q)
            throws IOException {
        for (int i = 0; i < q.length; i++) {
            salida.escribir("Q" + (i + 1) + "," + columna + "," + q[i]);
        }
    }

    /**
     * Calcula el resultado de la consulta estadística sobre el Estadigrafo global.
     * @param global Estadigrafo global que contiene los resultados de todos los fragmentos.
     * @return El resultado de la consulta estadística.
     * @throws IllegalStateException Si el nombre de la consulta no es válido.
     */
    private double resultado(Estadigrafo global) {
        switch (nombre) {
            case "suma": return global.suma();
            case "maximo": return global.maximo();
            case "minimo": return global.minimo();
            case "media": return global.media();
            case "varianza": return global.varianza();
            case "desviacion": return global.desviacionEstandar();
            default: throw new IllegalStateException(nombre);
        }
    }

    /**
     * Mezcla los resultados parciales de los Trabajadores y escribe los valores ordenados en el archivo de salida.
     * @param tareas Arreglo de Trabajadores que procesaron los fragmentos.
     * @param salida Archivo de salida donde se escribirán los resultados.
     * @param n Cantidad total de valores a mezclar.
     * @param porcentajes Arreglo con los porcentajes para calcular percentiles.
     * @return Arreglo con los valores correspondientes a los percentiles solicitados.
     * @throws IOException Si ocurre un error al escribir en el archivo de salida.
     */
    private double[] mezclar(Trabajador[] tareas, ArchivoCompartido salida, long n, double[] porcentajes)
            throws IOException {
        int[] cursor = new int[tareas.length];
        double[] resultados = new double[porcentajes.length];
        double anterior = 0;

        for (long fila = 0; fila < n; fila++) {
            int elegido = -1;
            double menor = 0;
            
            for (int i = 0; i < tareas.length; i++) {
                Estadigrafo parcial = tareas[i].parcial;
                if (cursor[i] < parcial.cantidad()) {
                    double candidato = parcial.valor(cursor[i]);
                    if (elegido == -1 || candidato < menor) {
                        menor = candidato;
                        elegido = i;
                    }
                }
            }
            cursor[elegido]++;
            if (nombre.equals("ordenar")) {
                salida.escribir(Double.toString(menor));
            }
            for (int i = 0; i < porcentajes.length; i++) {
                double posicion = porcentajes[i] / 100 * (n - 1);
                if (fila == Math.ceil(posicion)) {
                    if (posicion == fila) {
                        resultados[i] = menor;
                    } else {
                        resultados[i] = Estadigrafo.interpolar(anterior, menor, posicion);
                    }
                }
            }
            anterior = menor;
        }
        return resultados;
    }
}
