package mx.unam.consumidor;

import mx.unam.buffer.BufferCompartido;

public class Consumidor<T> {
    
    protected BufferCompartido<T> buffer;


    public Consumidor(BufferCompartido<T> buffer) {
        this.buffer = buffer;
    }

    protected T consumir() throws InterruptedException {
        return this.buffer.tomar();
    }
}
