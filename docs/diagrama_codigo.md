# Diagramas y guía para explicar el código

Los bloques `mermaid` se ven en VS Code (extensión "Markdown Preview Mermaid Support") y en GitHub.

## 1. Vista general (una sola imagen)

```
                         ┌──────────────────────────────┐
   usuario ───────────►  │ App (main)                   │
                         │  - orquesta todo el flujo    │
                         └──────────┬───────────────────┘
                                    │ pregunta con
                                    ▼
                         ┌──────────────────────────────┐
                         │ Menu: ruta, hilos?, virtual?,│
                         │ k, consulta, columnas, filtro│
                         └──────────┬───────────────────┘
                                    │
              ┌─────────────────────┴───────────────────────┐
              │ ¿con hilos?                                 │
              ▼ no                                          ▼ sí
      ┌──────────────┐                         ┌──────────────────────┐
      │ Secuencial   │                         │ DivisorArchivo       │
      │ (hilo actual)│                         │ CSV → k×núcleos      │
      └──────┬───────┘                         │ chunk_i.csv (temp)   │
             │                                 └──────────┬───────────┘
             │                                            ▼
             │                                 ┌──────────────────────┐
             │                                 │ Manager              │
             │                                 │ ExecutorService      │
             │                                 │ plataforma | virtual │
             │                                 └──────────┬───────────┘
             ▼                                            ▼
      ┌─────────────────────────────────────────────────────────────┐
      │ N × Trabajador (Runnable), uno por fragmento                │
      │  lee línea → Csv.separar → Validaciones → Filtro / Estadigrafo
      │  acumula en StringBuilder local (64 KB)                     │
      └──────────────────────────┬──────────────────────────────────┘
                                 │ escribirBloque() (synchronized)
                                 ▼
                      ┌─────────────────────┐
                      │ ArchivoCompartido   │──► resultados/filtrado_*.csv
                      │ (salida + log)      │──► resultados/errores_*.log
                      └─────────────────────┘
                                 │
                 (modo estadísticas) Estadigrafo.combinar() → Consulta.escribir()
                                 │
                                 ▼
                      resultados/estadisticas_*.txt  +  borrar carpeta temporal
```

## 2. Diagrama de clases

```mermaid
classDiagram
    class App {
        +main(String[] args)
        -leerCabecera(File)
    }
    class Menu {
        +seleccionarEntradas() File[]
        +solicitarMultiplicador() int
        +solicitarTipoConsulta() int
        +solicitarColumnas(int) int[]
        +solicitarFiltro(int[]) Filtro
        +confirmar(String) boolean
    }
    class DivisorArchivo {
        +dividir(File, File, int) File[]
        +limpiar(File)
    }
    class Procesador {
        <<abstract>>
        +procesar(File[], File, File, int[], Filtro)
        +analizar(...) Estadigrafo
        ~ejecutar(Trabajador[])*
        -ejecutarLote(...)
    }
    class Secuencial {
        ~ejecutar(Trabajador[])
    }
    class Manager {
        -usarHilosVirtuales : boolean
        ~ejecutar(Trabajador[])
    }
    class Trabajador {
        <<Runnable>>
        +parcial : Estadigrafo
        +leidas, aceptadas, errores
        +run()
    }
    class ArchivoCompartido {
        +escribir(String)
        +escribirBloque(CharSequence)
        +error(...)
    }
    class Filtro {
        +opera(String[]) boolean
    }
    class Estadigrafo {
        +agregar(double, String)
        +combinar(Estadigrafo)
        +getMediana() / getCuartil() / getPercentil()
    }
    class Consulta {
        +escribir(Estadigrafo, Trabajador[], ArchivoCompartido, String)
    }
    class Csv {
        +separar(String) String[]
        +numero(String) double
    }
    class Validaciones {
        +registro(String[], int)
        +percentil(double)
    }

    App --> Menu
    App --> DivisorArchivo
    App --> Procesador
    Procesador <|-- Secuencial
    Procesador <|-- Manager
    Procesador ..> Trabajador : crea uno por archivo
    Manager ..> Trabajador : lo ejecuta en un pool
    Trabajador --> ArchivoCompartido
    Trabajador --> Filtro
    Trabajador --> Estadigrafo : parcial
    Trabajador ..> Csv
    Trabajador ..> Validaciones
    Procesador --> Consulta
    Consulta ..> Estadigrafo : global
    Menu ..> Filtro : crea
```

## 3. Secuencia de una ejecución concurrente

```mermaid
sequenceDiagram
    actor U as Usuario
    participant A as App
    participant M as Menu
    participant D as DivisorArchivo
    participant G as Manager
    participant T as Trabajador (xN)
    participant F as ArchivoCompartido

    U->>A: ejecuta el programa
    A->>M: ruta, hilos, virtuales, k, consulta
    M-->>A: configuración
    A->>D: dividir(csv, temp, k × núcleos)
    D-->>A: chunk_0.csv ... chunk_N-1.csv
    A->>G: procesar(fragmentos, salida, log, ...)
    G->>G: crea pool (plataforma o virtual)
    par un hilo por fragmento
        G->>T: submit(Trabajador i)
        T->>T: leer, validar, filtrar / agregar
        T->>F: escribirBloque() cada 64 KB
    end
    G->>G: awaitTermination()
    G-->>A: leídas, aceptadas, errores, tiempo
    A->>D: limpiar(carpeta temporal)
    A-->>U: resultados/ y tiempos
```

## 4. Plataforma vs. virtuales (solo cambia el pool)

```
                    Manager.ejecutar(tareas)
                              │
              ┌───────────────┴────────────────┐
   usarHilosVirtuales = false          usarHilosVirtuales = true
              │                                │
 newFixedThreadPool(tareas.length)   newVirtualThreadPerTaskExecutor()
              │                                │
 1 hilo del SO por fragmento         1 hilo virtual por fragmento,
 (k × núcleos hilos)                 montado en pocos hilos portadores;
                                     si bloquea en E/S, la JVM lo desmonta
              │                                │
              └───────────────┬────────────────┘
                              ▼
              Trabajador (mismo código en ambos)
```

## 5. Guía para explicarlo (orden sugerido, ≈ 3 min)

1. **Qué hace** (20 s): filtra y calcula estadísticas sobre un CSV de 32.4 M de filas, de forma secuencial o concurrente.
2. **Mapa general** (30 s): enseña el diagrama 1 y recorre de arriba abajo: Menú → división → Manager → Trabajadores → archivo compartido.
3. **Patrón Manager–Worker** (40 s): el `Manager` solo reparte y espera; cada `Trabajador` procesa su fragmento de forma independiente. Diagrama 3.
4. **Herencia** (20 s): `Procesador` tiene el flujo común; `Secuencial` y `Manager` solo cambian cómo se ejecutan los trabajadores. Diagrama 2.
5. **Sincronización** (30 s): cada trabajador acumula en su propio buffer y vuelca por bloques de 64 KB en un método `synchronized`. Así hay pocas esperas y no hay condiciones de carrera.
6. **Hilos de plataforma vs. virtuales** (30 s): diagrama 4. El Worker es idéntico; solo cambia el pool.
7. **k** (20 s): fragmentos = `k × núcleos`. Con 12 núcleos, k=2 da 24 fragmentos.
8. **Limpieza** (10 s): la carpeta temporal se borra con `try/finally` y con un shutdown hook.

### Frases clave

- «El archivo se parte por bytes, pero el corte se mueve al siguiente salto de línea para no partir un registro.»
- «Cada fragmento lleva la cabecera, así un `Trabajador` lo lee como un CSV completo.»
- «El `Estadigrafo` parcial de cada hilo se combina al final en uno global.»

### Para no sobrestimar

- No hay genéricos propios; solo usamos colecciones genéricas del JDK.
- En el modo estadísticas, `Estadigrafo` guarda los valores de la columna en memoria. Solo el filtrado procesa sin cargar todo.
- Por qué los hilos de plataforma empeoran con k alto en RAM es una hipótesis, no algo medido.
