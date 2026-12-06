package mx.unam.manejadorTrabajador;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Manager extends Procesador {

    private final boolean usarHilosVirtuales;

    public Manager() {
        this(false);
    }

    public Manager(boolean usarHilosVirtuales) {
        this.usarHilosVirtuales = usarHilosVirtuales;
    }

    /**
     * Ejecuta un arreglo de Trabajadores usando un pool de hilos (de plataforma o virtuales)
     * y espera a que todos terminen.
     *
     * @param tareas Arreglo de Trabajadores a ejecutar.
     * @throws InterruptedException Si algún hilo es interrumpido mientras se espera a que terminen.
     */
    @Override
    void ejecutar(Trabajador[] tareas) throws InterruptedException {
        if (tareas.length == 0) {
            return;
        }

        ExecutorService pool = usarHilosVirtuales
                ? Executors.newVirtualThreadPerTaskExecutor()
                : Executors.newFixedThreadPool(tareas.length);

        try {
            for (Trabajador tarea : tareas) {
                pool.submit(tarea);
            }
            pool.shutdown();
            while (!pool.awaitTermination(1, TimeUnit.HOURS)) {
                // Sigue esperando hasta que terminen todos los Workers.
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            throw e;
        }
    }
}
