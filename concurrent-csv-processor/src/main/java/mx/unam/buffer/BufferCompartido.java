package mx.unam.buffer;

import java.util.ArrayDeque;
import java.util.NoSuchElementException;
import java.util.Queue;

public class BufferCompartido<T> {

    private final int capacidad;
    private final Queue<T> buffer; // Cambiar por lista o segun la operacion cierta estructura de datos o un
                                   // arraylist
    private boolean cerrado = false;

    // bufferwriterstream par almacenar

    public BufferCompartido(int capacidad) {
        if (capacidad < 1)
            throw new IllegalStateException();

        this.capacidad = capacidad;
        this.buffer = new ArrayDeque<T>();
    }

    public synchronized T tomar() throws InterruptedException {

        while (this.buffer.isEmpty() && !this.cerrado) {
            wait();
        }

        if (this.buffer.isEmpty()) {
            return null;
        }

        T datos = this.buffer.remove();
        notifyAll();

        return datos;
    }

    public synchronized void insertar(T datos) throws InterruptedException {
        while (this.buffer.size() >= this.capacidad) {
            wait();
        }
        this.buffer.add(datos);
        notifyAll();
    }

    public synchronized boolean esVacio() {
        return this.buffer.isEmpty();
    }

    // hay que considerar escritura y liberacion de espacio en el buffer
    public synchronized void cerrar() {
        this.cerrado = true;
        notifyAll();
    }
}
