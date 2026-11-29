package mx.unam.productor;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

import mx.unam.buffer.BufferCompartido;
import mx.unam.controladores.Manejador;
import mx.unam.modelos.RegistroCSV;

import java.io.File;
import java.io.FileNotFoundException;

public class ProductorCSV extends Productor<RegistroCSV> implements Runnable {

    private BufferedReader archivo;
    private String condicion;
    private String[] cabecera;
    private RegistroCSV registro;
    private Manejador m;

    public ProductorCSV(File fragmento, String condicion, BufferCompartido<RegistroCSV> buffer, String[] cabecera, Manejador m)
            throws FileNotFoundException {
        super(buffer);
        this.archivo = new BufferedReader(new FileReader(fragmento));
        this.condicion = condicion;
        this.cabecera = cabecera;
        this.m = m;
    }

    @Override
    public void run() {
        String linea;
        boolean nombresCampos = false;
        String[] campos;
        try {
            while ((linea = archivo.readLine()) != null) {
                this.registro = new RegistroCSV("ruta_prueba", true);
                if (!nombresCampos) {
                    nombresCampos = true;
                    continue;
                }
                campos = linea.split(",",-1);
                for(int i = 0;i<campos.length; i++){
                   this.registro.insertar(cabecera[i], campos[i] );
                }
                this.producir(this.registro);
            }
        } catch (IOException ioe) {
            System.err.println("ERROR" + ioe.getMessage());
        }catch (InterruptedException ie){
            System.err.println("ERROR" + ie.getMessage());
        }


    }
    // la lectura y operaciones pueden ser una uteleria u otro controlador

}
