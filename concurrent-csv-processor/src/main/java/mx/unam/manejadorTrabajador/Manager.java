package mx.unam.manejadorTrabajador;

public final class Manager extends Procesador {

    /**   
     * Ejecuta un arreglo de Trabajadores en hilos separados, y espera a que todos terminen.
     * @param tareas Arreglo de Trabajadores a ejecutar.
     * @throws InterruptedException Si algún hilo es interrumpido mientras se espera a que terminen todos los Trabajadores.
     * @see mx.unam.manejadorTrabajador.Trab
     */
    @Override
    void ejecutar(Trabajador[] tareas) throws InterruptedException {

        Thread[] hilos = new Thread[tareas.length];
        for (int i = 0; i < tareas.length; i++) {
            hilos[i] = new Thread(tareas[i], "worker-" + i);
            hilos[i].start();
        }

        // Todos los hilos ya están corriendo; ahora se espera a cada uno.
        InterruptedException interrupcion = null;
        for (Thread hilo : hilos) {
            while (hilo.isAlive()) {
                try {
                    hilo.join();
                } catch (InterruptedException e) {
                    // Se sigue esperando: no cerrar archivos mientras haya Workers activos.
                    interrupcion = e;
                }
            }
        }

        if (interrupcion != null) {
            throw interrupcion;
        }
    }
}