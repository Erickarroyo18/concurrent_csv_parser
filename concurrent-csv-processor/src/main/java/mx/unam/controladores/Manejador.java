package mx.unam.controladores;

import java.io.File;

import mx.unam.buffer.BufferCompartido;
import mx.unam.productor.ProductorCSV;
import mx.unam.consumidor.ConsumidorCSV;
import mx.unam.modelos.RegistroCSV;

public class Manejador {

    public static void main(String[] args) throws Exception {

        Manejador m = new Manejador();
        String s = System.getProperty("user.dir");
        System.out.println(s);

        BufferCompartido<RegistroCSV> buffer = new BufferCompartido<>(100);

        File archivo = new File(
                "datos/datos.csv");

        String[] cabecera = { "f1", "f2", "f3", "f4", "f5" };

        ProductorCSV productor = new ProductorCSV(
                archivo, "", buffer, cabecera, m);

        ConsumidorCSV consumidor = new ConsumidorCSV(
                buffer, cabecera, new String[0], m);

        Thread hiloProductor = new Thread(productor);
        Thread hiloConsumidor = new Thread(consumidor);

        // Iniciar ejecución concurrente
        hiloConsumidor.start();
        hiloProductor.start();

        // Esperar al productor
        hiloProductor.join();

        // Notificar el fin de la producción
        buffer.cerrar();

        // Esperar al consumidor
        hiloConsumidor.join();

        System.out.println("Procesamiento terminado");
    }
}