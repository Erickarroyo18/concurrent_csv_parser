package mx.unam.manejadorTrabajador;

import java.io.*;

import mx.unam.buffer.ArchivoCompartido;
import mx.unam.controladores.Consulta;
import mx.unam.controladores.Validaciones;
import mx.unam.csv.Csv;
import mx.unam.operaciones.Estadigrafo;
import mx.unam.operaciones.Filtro;

public class Trabajador implements Runnable {

    private final File archivo;
    private final String cabecera;
    private final int[] columnas;      // null significa todas
    private final Filtro filtro;       // null significa sin criterio
    private final Consulta consulta;   // null en modo filtrado
    private final ArchivoCompartido buffer;

    // Filas aceptadas pendientes de volcar; solo las toca el hilo de este Trabajador.
    private static final int UMBRAL_BLOQUE = 64 * 1024;
    private final StringBuilder local = new StringBuilder(UMBRAL_BLOQUE + 1024);

    public final Estadigrafo parcial = new Estadigrafo();
    public long leidas;
    public long aceptadas;
    public long errores;
    public IOException fallo;

    Trabajador(File archivo, String cabecera, int[] columnas,
            Filtro filtro, Consulta consulta, ArchivoCompartido buffer) {
        this.archivo = archivo;
        this.cabecera = cabecera;
        this.columnas = columnas;
        this.filtro = filtro;
        this.consulta = consulta;
        this.buffer = buffer;
    }

    @Override
    public void run() {
        int total = Csv.separar(cabecera).length;

        try (BufferedReader lector = new BufferedReader(new FileReader(archivo))) {
            String encabezado = lector.readLine();
            if (!cabecera.equals(encabezado)) {
                buffer.error(archivo.getName(), 1, "Cabecera distinta o ausente", encabezado);
                throw new IOException("Cabecera incompatible");
            }

            String linea;
            while ((linea = lector.readLine()) != null) {
                leidas++;
                try {
                    String[] campos = Csv.separar(linea);
                    Validaciones.registro(campos, total);
                    procesar(campos);
                } catch (IllegalArgumentException e) {
                    errores++;
                    // leidas cuenta desde la primera línea de datos; +1 suma la cabecera.
                    buffer.error(archivo.getName(), leidas + 1, e.getMessage(), linea);
                }
            }

            volcar();

            if (consulta != null && Estadigrafo.requiereOrden(consulta.nombre)) {
                parcial.ordenarLocal();
            }

        } catch (IOException | RuntimeException e) {
            // run() no puede propagar una IOException al hilo que llamó a start().
            fallo = new IOException(archivo + ": " + e.getMessage(), e);
        }
    }

    private void procesar(String[] campos) throws IOException {

        if (consulta != null) {
            String dato = Csv.valor(campos[consulta.indice]);
            parcial.agregar(Csv.numero(dato), consulta.nombre);
            aceptadas++;
            return;
        }

        // Sin filtro se aceptan todos los registros.
        if (filtro == null || filtro.opera(campos)) {
            local.append(Procesador.proyectar(campos, columnas)).append(System.lineSeparator());
            if (local.length() >= UMBRAL_BLOQUE) {
                volcar();
            }
            aceptadas++;
        }
    }

    /** Vuelca al archivo compartido las filas acumuladas con un solo acceso al lock. */
    private void volcar() throws IOException {
        if (local.length() > 0) {
            buffer.escribirBloque(local);
            local.setLength(0);
        }
    }
}
