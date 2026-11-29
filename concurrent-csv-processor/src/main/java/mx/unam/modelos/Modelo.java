package mx.unam.modelos;

public abstract class Modelo {

    protected String archivo;
    protected boolean habilitado;

    /**
     * Contructor
     * @param archivo nombre de archivo del cual proviene el registro
     * @param habilitado representa si el registro es operable
     */
    public Modelo(String archivo, boolean habilitado){
        this.archivo = archivo;
        this.habilitado = habilitado;
    }


}
