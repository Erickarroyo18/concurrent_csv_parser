package mx.unam.buffer;

import java.util.ArrayDeque;
import java.util.Queue;

public class BufferCompartido<T> {

    private final int capacidad;
    private final Queue<T> buffer;
    private boolean cerrado = false;

    /**
     * Constructor de la clase BufferCompartido.
     * 
     * @param capacidad La capacidad máxima del buffer compartido.
     */
    public BufferCompartido(int capacidad) {
        if (capacidad < 1)
            throw new IllegalStateException();

        this.capacidad = capacidad;
        this.buffer = new ArrayDeque<T>();
    }

    /**
     * Toma un elemento del buffer compartido de manera sincronizada.
     * 
     * @return El elemento tomado del buffer, o null si el buffer está cerrado y
     *         vacío.
     * @throws InterruptedException Si el hilo es interrumpido mientras espera.
     */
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

    /**
     * Inserta un elemento en el buffer compartido de manera sincronizada.
     * 
     * @param datos El elemento a insertar en el buffer.
     * @throws InterruptedException Si el hilo es interrumpido mientras espera.
     */
    public synchronized void insertar(T datos) throws InterruptedException {
        while (this.buffer.size() >= this.capacidad) {
            wait();
        }
        this.buffer.add(datos);
        notifyAll();
    }

    /**
     * Verifica si el buffer compartido está vacío de manera sincronizada.
     * 
     * @return true si el buffer está vacío, false en caso contrario.
     */
    public synchronized boolean esVacio() {
        return this.buffer.isEmpty();
    }

    /**
     * Cierra el buffer compartido de manera sincronizada, indicando que no se pueden insertar más elementos.
     * Notifica a todos los hilos en espera que el buffer ha sido cerrado.
     */
    public synchronized void cerrar() {
        this.cerrado = true;
        notifyAll();
    }
}
