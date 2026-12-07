# Guía de archivos del proyecto

Mini guion para explicar qué hace cada archivo y cómo se conectan.

## Mini guion (≈ 1 minuto)

> El programa es una aplicación de consola en Java 21, sin librerías externas. `App` es el punto de
> entrada: usa `Menu` para preguntar al usuario qué archivo procesar y qué consulta hacer (filtrar
> registros o calcular estadísticas). Después crea un `Procesador`: `Secuencial` si se trabaja con un
> solo hilo, o `Manager` si se trabaja con hilos.
>
> En modo concurrente, `DivisorArchivo` parte el CSV en `k × núcleos` fragmentos dentro de una carpeta
> temporal. El `Manager` lanza un `Trabajador` por fragmento en un pool de hilos (de plataforma o
> virtuales). Cada `Trabajador` lee su fragmento con `Csv`, valida la línea con `Validaciones`, aplica
> `Filtro` o acumula en un `Estadigrafo`, y vuelca sus resultados por bloques a `ArchivoCompartido`, que
> es quien escribe, sincronizado, en el único archivo de salida y en el log de errores.
>
> Al terminar, `Consulta` combina los resúmenes parciales en uno global, se borra la carpeta temporal,
> y se imprimen líneas leídas, aceptadas, errores y tiempo. Fuera de la aplicación,
> `scripts/Herramientas.java` ejecuta los benchmarks y los análisis que usamos en el reporte.

## Flujo en una línea

`App` → `Menu` → (`DivisorArchivo`) → `Manager`/`Secuencial` → N × `Trabajador` (`Csv`, `Validaciones`, `Filtro`/`Estadigrafo`) → `ArchivoCompartido` → `resultados/`

## Código de la aplicación (`concurrent-csv-processor/src/main/java/mx/unam/`)

| Archivo | Qué hace |
|---|---|
| `App.java` | Punto de entrada. Orquesta todo el flujo: pide entradas, elige secuencial o concurrente, divide el archivo, ejecuta, imprime tiempos y borra la carpeta temporal (con `try/finally` y un shutdown hook). Captura las `IOException` y errores de entrada. |
| `controladores/Menu.java` | Toda la interacción con el usuario por consola: ruta del CSV o carpeta, hilos sí/no, hilos virtuales, valor de `k`, tipo de consulta, columnas, criterio del filtro, columna de estadísticas, percentil. También imprime estadísticas, tiempo y ruta de salida. Lanza `EntradaTerminadaException` si se cierra la entrada. |
| `controladores/Consulta.java` | Representa una consulta estadística (nombre, columna, percentil). Combina los resultados parciales de los trabajadores y escribe en la salida el resumen, los cuartiles y los valores ordenados (mezcla de los arreglos ya ordenados). |
| `controladores/Validaciones.java` | Validaciones pequeñas: que una línea tenga tantos campos como la cabecera, que haya datos y que el percentil esté entre 0 y 100. |
| `csv/Csv.java` | Lectura de CSV: `separar` parte una línea en campos respetando comillas y comas; `valor` quita las comillas; `numero` convierte a número validando que sea finito. |
| `csv/DivisorArchivo.java` | Divide el CSV grande en `numPartes` subarchivos (`chunk_i.csv`) en una carpeta temporal. Los cortes son por rangos de bytes ajustados al siguiente `\n` para no partir registros, y copia la cabecera a cada fragmento. `limpiar` borra la carpeta temporal. |
| `manejadorTrabajador/Procesador.java` | Clase base abstracta. Valida columnas y cabeceras, abre salida y log, crea un `Trabajador` por archivo, ejecuta el lote, combina los resultados y calcula leídas / aceptadas / errores y líneas por segundo. Las subclases solo definen **cómo** se ejecutan los trabajadores. |
| `manejadorTrabajador/Secuencial.java` | Ejecuta los trabajadores uno tras otro en el hilo actual (línea base del benchmark). |
| `manejadorTrabajador/Manager.java` | El **Manager** del patrón Manager–Worker: usa un `ExecutorService` (pool fijo de hilos de plataforma, o un hilo virtual por tarea) y espera a que todos terminen. |
| `manejadorTrabajador/Trabajador.java` | El **Worker** (`Runnable`). Lee su fragmento línea por línea, valida, filtra o agrega a su `Estadigrafo` parcial, y acumula las filas aceptadas en un `StringBuilder` local que vuelca al archivo compartido cada 64 KB. Guarda sus contadores y cualquier fallo. |
| `buffer/ArchivoCompartido.java` | Único punto de escritura compartido. Métodos `synchronized` (`escribir`, `escribirBloque`, `error`) sobre la salida y el log, para evitar condiciones de carrera. |
| `operaciones/Filtro.java` | Un criterio `colN operador valor` (`= != < > <= >=`). `opera` decide si una fila pasa; los operadores de orden solo con números. |
| `operaciones/Estadigrafo.java` | Acumulador estadístico: conteo, suma, mínimo, máximo, media, varianza, desviación, tabla de frecuencias, y (con orden) mediana, cuartiles y percentiles con merge sort propio. `combinar` junta los parciales de varios hilos. Guarda los valores en un arreglo, así que el modo estadísticas mantiene la columna en memoria. |

## Herramientas y configuración

| Archivo / carpeta | Qué hace |
|---|---|
| `scripts/Herramientas.java` | Lanzador en Java (sin compilar aparte). Tiene tres modos: `benchmark` (mide secuencial, plataforma y virtuales con k = 1..4, con repeticiones intercaladas, y guarda un CSV), `estadisticas` (maneja la app real para obtener las métricas globales y la recompra por posición) y `productos` (agrupa por `product_id` y calcula los más comprados, los más recomprados y la concentración). |
| `concurrent-csv-processor/pom.xml` | Configuración de Maven (opcional). Se puede compilar solo con `javac`. |
| `README.md` | Cómo compilar, ejecutar y usar la app y las herramientas; estructura y limitaciones conocidas. |
| `.gitignore` | Ignora datos grandes, `target/`, clases compiladas, carpetas temporales y las salidas de `resultados/` (salvo `bench/` y `analisis/`). |

## Datos y resultados

| Ruta | Contenido |
|---|---|
| `data/` | Archivos de Instacart (`order_products__prior.csv` es el que se usa; 32,434,489 filas). No se suben al repo (`.gitignore`); el enlace está en `enlace_dataset.txt` dentro de los zips. |
| `resultados/*.csv`, `*.txt`, `*.log` | Salidas de las corridas de la app: `filtrado_<marca>.csv`, `estadisticas_<marca>.txt`, `errores_<marca>.log`. |
| `resultados/bench/` | CSV crudos del benchmark (`ws*` = workstation; `ws3_ram_*` = con la carpeta temporal en RAM, `/dev/shm`). De aquí salen las gráficas de tiempo y aceleración. |
| `resultados/analisis/` | Salidas del análisis: `global.txt`, `por_posicion.csv` (recompra por posición en el carrito), `productos_*` (top de compras, top de recompra, concentración, resumen). |

## Entrega y documentación

| Ruta | Contenido |
|---|---|
| `entrega/` | Archivos a entregar: `Equipo04_codigoSecuencial.zip`, `Equipo04_codigoHilos.zip`, `Equipo04_presentacion.pdf`, `Equipo04_reporte.pdf`. |
| `docs/guion_presentacion.md` | Guion por diapositiva y preguntas probables. |
| `docs/preguntas.md` | Preguntas probables (versión corta). |
| `docs/guia_archivos.md` | Este archivo. |
| `PROYECTO FINAL 2027-1.pdf` | Enunciado del proyecto. |
| `examples/` | Carpeta de ejemplos del proyecto. |
| `codigoSecuencial/`, `codigoHilos/` (raíz) | Prototipo anterior, sin seguimiento en git y no usado para los zips de entrega. Conviene borrarlo o ignorarlo antes de entregar. |

## Dónde se vive cada requisito del proyecto

- **Manager–Worker:** `Manager` + `Trabajador`.
- **División del archivo:** `DivisorArchivo`.
- **Exclusión mutua en la salida:** `ArchivoCompartido`.
- **Comparación secuencial vs. concurrente:** `Secuencial` / `Manager` y `Herramientas benchmark`.
- **Hilos de plataforma vs. virtuales:** opción en `Menu`, implementada en `Manager`.
- **Estadísticas:** `Estadigrafo` + `Consulta`.
