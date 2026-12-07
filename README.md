# Procesador concurrente de CSV (Java 21, solo JDK)

Aplicación de consola para filtrar y analizar CSV grandes (probada con
`order_products__prior.csv` de Instacart, 32.4 M de registros). Tiene dos modos:

- **Secuencial:** un solo hilo recorre el archivo.
- **Concurrente (Manager–Worker):** el archivo se divide en `k × núcleos` fragmentos dentro de una
  carpeta temporal; un pool de hilos (de plataforma o virtuales) procesa un fragmento por hilo, y
  todos escriben en un único archivo de salida. La carpeta temporal se borra al terminar, incluso
  si hay un error o se interrumpe el programa.

No usa bibliotecas externas. Requiere JDK 21 o superior.

## Compilar y ejecutar

Desde la raíz del repositorio (sirve igual en Linux, macOS y Windows):

```sh
javac -encoding UTF-8 -d out $(find concurrent-csv-processor/src/main -name "*.java")
java -cp out mx.unam.App
```

En Windows (PowerShell):

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem concurrent-csv-processor/src/main -Recurse -Filter *.java).FullName
java -cp out mx.unam.App
```

Con Maven (opcional): `cd concurrent-csv-processor && mvn compile exec:java`.

## Uso

El programa es interactivo. Pregunta, en orden:

1. Ruta de un archivo `.csv` o de una carpeta con varios `.csv` (todos con la misma cabecera).
2. Si se procesa con hilos y, en ese caso, si se usan hilos virtuales y el valor de **k**
   (fragmentos por núcleo; Enter = 1). Con una carpeta de varios CSV no se divide: un hilo por archivo.
3. Un menú de consultas:
   - **Búsqueda de registros:** columnas de interés (`1, 3, 5` o `*` para todas) y un criterio
     `colN operador valor`, por ejemplo `col1 <= 18` o `col2 = "mexicano"`.
     Operadores: `=  !=  <  >  <=  >=` (los de orden solo con números).
   - **Cálculo de estadísticas** sobre una columna numérica (conteo, suma, media, varianza,
     mínimo, máximo y, opcionalmente, mediana y cuartiles).

Los resultados se guardan en `resultados/`:

| Archivo | Contenido |
|---|---|
| `filtrado_<marca>.csv` / `estadisticas_<marca>.txt` | Salida única que consolida a todos los hilos |
| `errores_<marca>.log` | Líneas que no se pudieron procesar y el motivo |

Al final de cada consulta se imprime el número de fragmentos, líneas leídas, aceptadas y con error,
el tiempo y las líneas por segundo. En modo concurrente también se imprime el tiempo de división y
el de limpieza.

## Benchmark y análisis estadístico

Las herramientas también están en Java (solo JDK, multiplataforma) y se ejecutan con el lanzador
de archivos fuente de Java 21, sin compilar aparte, desde la raíz del repositorio:

```sh
java scripts/Herramientas.java benchmark <dataset.csv> [repeticiones=5] ["col4 = 1"] [salida.csv]
java scripts/Herramientas.java estadisticas <dataset.csv> [directorio_salida]
java scripts/Herramientas.java productos    <dataset.csv> [directorio_salida] [minimo_compras=1000]
```

Variables de entorno opcionales: `KS` (multiplicadores), `POSICIONES` (posiciones del carrito),
`CLASES` (clases ya compiladas, si solo hay JRE) y `TMPDIR` (carpeta de trabajo, p. ej. `/dev/shm`
para medir con los fragmentos en memoria).

`estadisticas` usa la propia aplicación (modo búsqueda y luego modo estadísticas) y escribe
`global.txt` y `por_posicion.csv` en `resultados/analisis/`. `productos` agrupa por `product_id` en un
solo recorrido del archivo (no usa el menú) y escribe los productos más comprados y más recomprados,
la concentración de las compras y un resumen en la misma carpeta.

### Benchmark

Ejecuta la aplicación real en secuencial y en hilos de plataforma y virtuales con k = 1..4
(variable `KS` para cambiarlos), intercalando las configuraciones en cada repetición. Guarda todas
las corridas en un CSV y muestra mínimo, mediana y máximo del **tiempo total** (división +
procesamiento + limpieza). Los resultados de las corridas reportadas están en `resultados/bench/`.

Las cifras dependen mucho del equipo y de la carga del sistema; conviene medir con el equipo en
reposo y reportar la mediana con el rango, no una sola corrida.

## Estructura

```
concurrent-csv-processor/src/main/java/mx/unam/
  App.java                      punto de entrada y flujo principal
  controladores/                Menu (entrada del usuario), Consulta, Validaciones
  csv/                          Csv (lectura de campos), DivisorArchivo (fragmentos temporales)
  manejadorTrabajador/          Procesador (base), Secuencial, Manager (ExecutorService), Trabajador
  buffer/ArchivoCompartido.java escritura sincronizada de salida y log de errores
  operaciones/                  Filtro y Estadigrafo
```

## Limitaciones conocidas

- Espera CSV UTF-8 separado por comas y con cabecera (el BOM no se elimina).
- Cada registro debe ocupar una sola línea: un salto de línea dentro de un campo entre comillas
  se trata como línea inválida y puede quedar partido entre dos fragmentos.
- Se valida que cada línea tenga el mismo número de campos que la cabecera; las demás se envían a
  `errores_*.log`.
- Un `kill -9` no permite borrar la carpeta temporal `temp_chunks_*`; en ese caso se puede borrar a mano.
