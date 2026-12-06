package mx.unam.manejadorTrabajador;

public final class Secuencial extends Procesador {
    /**
     * Ejecuta un arreglo de Trabajadores en el hilo actual, uno tras otro.
     * 
     * @param tareas Arreglo de Trabajadores a ejecutar.
     * @see mx.unam.manejadorTrabajador.Trabajador
     */
    @Override
    void ejecutar(Trabajador[] tareas) {
        for (Trabajador tarea : tareas) {
            // Llamada ordinaria en el hilo actual.
            tarea.run();
        }
    }
}