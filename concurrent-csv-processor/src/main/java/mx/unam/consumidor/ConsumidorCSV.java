package mx.unam.consumidor;
// workers

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

import mx.unam.buffer.BufferCompartido;
import mx.unam.controladores.Manejador;
import mx.unam.modelos.RegistroCSV;

public class ConsumidorCSV extends Consumidor<RegistroCSV> implements Runnable {

    private String[] cabecera;
    private String[] operaciones;
    private float variableAux;
    private Manejador m;

    public ConsumidorCSV(BufferCompartido<RegistroCSV> buffer, String[] cabecera, String[] operaciones, Manejador m) {
        super(buffer);
        this.cabecera = cabecera;
        this.operaciones = operaciones;
        this.variableAux = 0.0f;//// doubles, y esto solo es para prueba de promedio
        this.m = m; //manejador mmmm
    }

    @Override
    public void run() {
        try {
            RegistroCSV registro;

            while ((registro = consumir()) != null) {

                agregarLineaACsv("salida/test1.csv", registro.toString());

            }

        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt(); //mmmmmm
        }

    }

    public static void agregarLineaACsv(String rutaArchivo, String lineaCsv) {
        try {
            Path path = Paths.get(rutaArchivo);
            //System.out.println("ruta",rutaArchivo);

            // Añade un salto de línea al final del texto
            String contenido = lineaCsv + System.lineSeparator();

            // CREATE: crea el archivo si no existe
            // APPEND: escribe al final sin borrar lo anterior
            Files.writeString(
                    path,
                    contenido,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);

        } catch (InvalidPathException e) {
            System.err.println("Error: La ruta del archivo tiene caracteres inválidos: " + e.getMessage());
        } catch (AccessDeniedException e) {
            System.err.println(
                    "Error: No tienes permisos de escritura o el archivo está abierto en otro programa (ej. Excel).");
        } catch (NoSuchFileException e) {
            System.err.println("Error: La carpeta donde intentas guardar el archivo no existe: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Error general de entrada/salida al escribir en el CSV: " + e.getMessage());
        } catch (SecurityException e) {
            System.err.println("Error de seguridad: El gestor de seguridad bloqueó el acceso al archivo.");
        }
    }

}
