package mx.unam.modelos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class RegistroCSV extends Modelo {
    
    private Map<String, String> metadatos;

    public RegistroCSV(String archivo, boolean habilitado){
        super(archivo, habilitado);
        this.metadatos = new HashMap<>();
    }

    public RegistroCSV(){
        super(new String(), false);
    }

    public String getArchivo() {
        return archivo;
    }

    public void setArchivo(String archivo) {
        this.archivo = archivo;
    }

    public boolean isHabilitado() {
        return habilitado;
    }

    public void setHabilitado(boolean habilitado) {
        this.habilitado = habilitado;
    }

    public Map<String, String> getMetadatos() {
        return metadatos;
    }

    public void setMetadatos(Map<String, String> metadatos) {
        this.metadatos = metadatos;
    }

    public void insertar(String campo, String dato){
        this.metadatos.put(campo, dato);
    }
    
    public String toString(){
        String s = this.printMetaDatos();
        return "Archivo: "+ this.archivo+ ", Habilitado: "+this.habilitado+ "["+ s+"]";
    }
    
    public String printMetaDatos(){
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = this.metadatos.keySet().iterator();
        String k;
        while(it.hasNext()){
            k = it.next();
            sb.append(this.metadatos.get(k)+ ", ");
        }
        return sb.toString();
    }
}
