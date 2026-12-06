package mx.unam.csv;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/**
 * Divide un archivo CSV grande en múltiples subarchivos dentro de una carpeta temporal,
 * ajustando los cortes a saltos de línea para no partir registros.
 */
public class DivisorArchivo {

    private static final int BUFFER_SIZE = 64 * 1024;

    /**
     * Divide el archivo CSV origen en {@code numPartes} subarchivos dentro de {@code carpetaTemp}.
     * Cada subarchivo incluye la cabecera original en su primera línea.
     *
     * @param origen      Archivo CSV original.
     * @param carpetaTemp Carpeta temporal donde se guardarán los fragmentos.
     * @param numPartes   Número de subarchivos a generar (ej. k * procesadores).
     * @return Arreglo con los subarchivos generados.
     * @throws IOException Si ocurre un error de lectura o escritura.
     */
    public static File[] dividir(File origen, File carpetaTemp, int numPartes) throws IOException {
        if (numPartes <= 1) {
            return new File[] { origen };
        }
        if (!carpetaTemp.exists() && !carpetaTemp.mkdirs()) {
            throw new IOException("No se pudo crear la carpeta temporal: " + carpetaTemp.getAbsolutePath());
        }

        List<File> chunks = new ArrayList<>();

        try (RandomAccessFile raf = new RandomAccessFile(origen, "r")) {
            long totalBytes = raf.length();
            if (totalBytes == 0) {
                throw new IOException("El archivo está vacío: " + origen.getName());
            }

            // Se copia la cabecera byte a byte (incluido un posible \r) y no con
            // RandomAccessFile.readLine(), que interpreta los bytes como Latin-1 y
            // corrompe acentos y ñ al reescribirlos.
            ByteArrayOutputStream cab = new ByteArrayOutputStream();
            int c;
            while ((c = raf.read()) != -1 && c != '\n') {
                cab.write(c);
            }
            if (cab.size() == 0) {
                throw new IOException("No se encontró cabecera en: " + origen.getName());
            }
            cab.write('\n');
            byte[] cabeceraBytes = cab.toByteArray();
            long inicioDatos = raf.getFilePointer();
            long bytesDatos = totalBytes - inicioDatos;

            if (bytesDatos <= 0) {
                return new File[] { origen };
            }

            long tamanoAprox = Math.max(1, bytesDatos / numPartes);
            long inicio = inicioDatos;
            int indice = 0;

            while (inicio < totalBytes) {
                long fin = (indice == numPartes - 1)
                        ? totalBytes
                        : Math.min(totalBytes, inicio + tamanoAprox);

                // Avanzar hasta el siguiente salto de línea para no cortar un registro
                if (fin < totalBytes) {
                    raf.seek(fin);
                    int b;
                    while ((b = raf.read()) != -1) {
                        fin++;
                        if (b == '\n') {
                            break;
                        }
                    }
                }

                File chunk = new File(carpetaTemp, "chunk_" + indice + ".csv");
                copiarRango(raf, inicio, fin, cabeceraBytes, chunk);
                chunks.add(chunk);

                inicio = fin;
                indice++;
            }
        }

        return chunks.toArray(new File[0]);
    }

    private static void copiarRango(RandomAccessFile raf, long inicio, long fin,
            byte[] cabeceraBytes, File destino) throws IOException {
        raf.seek(inicio);
        byte[] buffer = new byte[BUFFER_SIZE];
        long restantes = fin - inicio;

        try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(destino), BUFFER_SIZE)) {
            out.write(cabeceraBytes);
            while (restantes > 0) {
                int porLeer = (int) Math.min(buffer.length, restantes);
                int leidos = raf.read(buffer, 0, porLeer);
                if (leidos == -1) {
                    break;
                }
                out.write(buffer, 0, leidos);
                restantes -= leidos;
            }
        }
    }

    /**
     * Elimina la carpeta temporal y todo su contenido.
     *
     * @param carpetaTemp Carpeta temporal a eliminar.
     */
    public static void limpiar(File carpetaTemp) {
        if (carpetaTemp == null || !carpetaTemp.exists()) {
            return;
        }
        File[] archivos = carpetaTemp.listFiles();
        if (archivos != null) {
            for (File f : archivos) {
                if (f.isDirectory()) {
                    limpiar(f);
                } else {
                    f.delete();
                }
            }
        }
        carpetaTemp.delete();
    }
}
