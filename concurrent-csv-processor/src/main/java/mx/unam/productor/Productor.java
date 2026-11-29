package mx.unam.productor;

import mx.unam.buffer.BufferCompartido;

public class Productor<T> {
    
    protected BufferCompartido<T> buffer;


    public Productor(BufferCompartido<T> buffer) {
        this.buffer = buffer;

    }

    protected void producir(T datos) throws InterruptedException {
        this.buffer.insertar(datos);
    }
    
}
