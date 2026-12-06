package mx.unam.buffer;

import java.io.BufferedWriter;
import java.io.IOException;

// Monitor inspirado en E1_CuentaProtegidaMonitor.
public class ArchivoCompartido {
    private final BufferedWriter salida;
    private final BufferedWriter log;

    /**
     * Constructor de la clase ArchivoCompartido.
     * 
     * @param salida BufferedWriter para escribir los resultados en un archivo de
     *               salida.
     * @param log    BufferedWriter para escribir los registros de errores en un
     *               archivo de log.
     */
    public ArchivoCompartido(BufferedWriter salida, BufferedWriter log) {
        this.salida = salida;
        this.log = log;
    }

    /**
     * Escribe una fila en el archivo de salida de manera sincronizada.
     * 
     * @param fila La fila a escribir en el archivo de salida.
     * @throws IOException Si ocurre un error al escribir en el archivo de salida.
     */
    public synchronized void escribir(String fila) throws IOException {
        salida.write(fila);
        salida.newLine();
    }

    /**
     * Escribe un bloque de filas ya terminadas en salto de línea, con un solo
     * acceso al lock. Cada Trabajador acumula sus filas localmente y las vuelca
     * aquí por bloques, para no competir por el lock en cada fila.
     *
     * @param bloque Filas completas, cada una terminada con {@link System#lineSeparator()}.
     * @throws IOException Si ocurre un error al escribir en el archivo de salida.
     */
    public synchronized void escribirBloque(CharSequence bloque) throws IOException {
        salida.append(bloque);
    }

    /**
     * Registra un error en el archivo de log de manera sincronizada.
     * 
     * @param archivo El nombre del archivo donde ocurrió el error.
     * @param numero  El número de línea donde ocurrió el error.
     * @param motivo  La descripción del motivo del error.
     * @param fila    La fila que causó el error.
     * @throws IOException Si ocurre un error al escribir en el archivo de log.
     */
    public synchronized void error(String archivo, long numero, String motivo, String fila)
            throws IOException {
        log.write(archivo + " | línea " + numero + " | " + motivo + " | " + fila);
        log.newLine();
    }
}
