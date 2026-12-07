# Guion de la presentación

Duración estimada: unos 10 minutos. Una sección por diapositiva. Es un borrador para adaptarlo al estilo de cada quien.

## 1. Portada (20 s)

Buenos días. Somos el Equipo 4 y presentamos nuestro proyecto: procesamiento concurrente de archivos CSV en Java, con un análisis exploratorio sobre los datos de Instacart. Primero explicamos el problema y la solución, luego los resultados de rendimiento y, al final, lo que encontramos en los datos.

## 2. Problema y objetivo (45 s)

El problema es leer, filtrar y analizar archivos CSV de más de 30 millones de registros sin cargar todo en memoria y sin esperar demasiado. Todo se hace en Java puro, solo con el JDK. Para ello comparamos dos soluciones: una secuencial y otra concurrente con el patrón Manager–Worker. La concurrente divide el archivo en una carpeta temporal según el número de procesadores y borra esa carpeta al terminar. Con el resultado filtrado hacemos un análisis estadístico.

## 3. Conjunto de datos (40 s)

Usamos `order_products__prior.csv` de Instacart: 32,434,489 registros y 577.6 MB. Cada fila es un producto dentro de un pedido previo. Nos interesan dos campos: `add_to_cart_order`, que es la posición en que se agregó el producto, y `reordered`, que indica si ya lo habían comprado antes. Las fuentes están en la última diapositiva.

## 4. Diseño de la solución (60 s)

Arriba está la versión secuencial: un solo trabajador lee todo el archivo y produce el resultado. Abajo, la concurrente: `DivisorArchivo` parte el CSV en k por n fragmentos, donde n es el número de procesadores y k es un multiplicador que elige el usuario. Cada fragmento lo procesa un trabajador y todos escriben a un único archivo de salida. La división misma es secuencial: se lee en bloques de 64 KiB y se escribe cada bloque, cortando siempre en un salto de línea para no partir registros.

## 5. Arquitectura Manager–Worker (60 s)

El Manager crea una tarea por fragmento y las ejecuta en hilos de plataforma o virtuales, según elija el usuario. Cada trabajador, según la consulta, hace una de dos cosas. Si es un filtro, acumula las filas aceptadas y las escribe por bloques en el archivo compartido, con escritura sincronizada. Si son estadísticas, calcula resultados parciales y, al terminar todas las tareas, se combinan. Las líneas que no se pueden procesar van a un log de errores.

## 6. Flujo de ejecución (45 s)

Este es el recorrido completo del programa. Primero la configuración inicial: ruta del archivo, modo secuencial o concurrente, tipo de hilo y k. Si es concurrente, se divide el archivo. Luego aparece el menú de consultas, donde se puede filtrar o calcular estadísticas, y se pueden hacer varias consultas seguidas. Al salir se limpian los temporales y se termina. Todo se hace desde el menú, sin tocar el código.

## 7. Decisión de diseño (45 s)

Al principio teníamos un modelo productor–consumidor con un buffer compartido entre dos capas de hilos. Lo simplificamos: ahora cada trabajador filtra y calcula directamente, y solo escribe por bloques a la salida. Así hay menos comunicación entre hilos y se conserva el procesamiento concurrente.

## 8. Tiempo total: disco vs. memoria (90 s)

Medimos en una workstation con un Core i7-8700 (12 procesadores lógicos) y 31 GB de RAM, con el archivo completo. A la izquierda, escribiendo en disco: el secuencial tarda 18.6 s y las versiones concurrentes están entre 11.8 y 16.5 s. Los tiempos se parecen entre sí, con un piso cerca de 10 s. A la derecha, con fragmentos y salida en memoria: el secuencial tarda 9.2 s y la mejor concurrente 2.5 s. Los hilos de plataforma empeoran con k=3 y k=4, mientras que los virtuales se mantienen estables entre 2.6 y 3.0 s. Las barras de error son el mínimo y el máximo de 7 corridas en disco y 5 en memoria. En disco hubo una corrida de 44 s que quedó fuera de la escala.

## 9. Aceleración (60 s)

Aquí dividimos el tiempo secuencial entre el concurrente. En disco la mejor mejora es de 1.58 veces; en memoria llega a 3.75 veces, con hilos de plataforma y k=2. Los hilos virtuales dan entre 3.07 y 3.47 veces con cualquier k. Con la ley de Amdahl, usando la parte serial que medimos, esperaríamos entre 9 y 10 veces. Está muy por encima de lo observado. Eso apunta a que el límite es el acceso a disco, no la parte serial del programa. Esa comparación está en el reporte.

## 10. Recompra por posición (50 s)

Ya con los datos, calculamos qué proporción de productos eran recompras según su posición en el carrito. En la primera posición es 67.75 % y baja a 55.10 % en la décima y a 40.03 % en la quincuagésima. Una lectura posible es que la gente agrega primero lo que compra siempre. Son datos de asociación; no podemos asegurar la causa.

## 11. Concentración por producto (50 s)

Hay 49,677 productos distintos, pero el 1 % de ellos reúne el 42.8 % de las compras y el 10 % reúne el 81.4 %. A la derecha están los diez más comprados: casi todos son frutas y verduras, como banana, fresa y aguacate, y se recompran entre 68 % y 84 % de las veces, frente al 59 % global. Los de mayor recompra son sobre todo lácteos.

## 12. Conclusiones (60 s)

La concurrencia sí redujo el tiempo: 1.58 veces en disco y 3.75 en memoria sobre 32 millones de registros. Pero queda muy por debajo de lo que predice Amdahl, y el límite parece ser el disco. Con hilos de plataforma, más fragmentos no ayudan; con hilos virtuales el comportamiento es más estable. Estos resultados son de una sola máquina y un solo conjunto de datos, así que habría que repetirlos en otros equipos. Y en los datos, la recompra baja con la posición y las compras se concentran en pocos productos. Gracias; quedamos atentos a sus preguntas.

## 13. Referencias

Se deja en pantalla durante las preguntas.

---

## Preguntas probables

- **¿Por qué no mejora más en disco?** Todos los hilos escriben al mismo disco. Lo confirmamos porque en RAM la mejora sube de 1.58 a 3.75, pero no aislamos otras causas posibles.
- **¿Por qué los hilos de plataforma empeoran con k alto en RAM?** No lo probamos. Una posibilidad es la competencia por la escritura sincronizada y la cantidad de hilos, pero es una hipótesis.
- **¿Cómo evitan condiciones de carrera?** Cada trabajador acumula en su propio buffer y escribe por bloques en un método sincronizado del archivo compartido.
- **¿Cómo garantizan no partir una línea?** Los límites de cada fragmento se ajustan al siguiente salto de línea.
- **¿Por qué se mide el tiempo total?** Porque incluye división, procesamiento y limpieza; así la comparación con el secuencial es justa.

## Más preguntas que pueden hacer

Las respuestas se basan en el código y en las mediciones del proyecto. Donde algo es una hipótesis, la respuesta lo dice.

### Concurrencia y diseño

- **¿Cuántos hilos se crean?** Con hilos de plataforma, un pool fijo con un hilo por tarea, es decir, k·n hilos (n es el número de procesadores que reporta la JVM; en la workstation, 12). Con hilos virtuales, un hilo virtual por tarea.
- **¿Por qué usar más fragmentos que procesadores (k mayor que 1)?** Para que, si un fragmento tarda más, los demás trabajadores no queden esperando. Pero en nuestras mediciones subir k no ayudó con hilos de plataforma, y en RAM empeoró.
- **¿Por qué los hilos virtuales fueron más estables?** Medimos que lo fueron (2.65–3.01 s en RAM contra 2.46–7.08 s de plataforma), pero no investigamos la causa. Una posibilidad es que con k alto hay 36 o 48 hilos de plataforma en 12 procesadores lógicos.
- **¿Qué es la parte serial del programa?** La división del archivo (unos 0.23 s) y la limpieza de temporales. La lectura y el filtrado de cada fragmento sí son paralelos. Es una medición aproximada: no incluye, por ejemplo, el arranque de la JVM.
- **¿La división del archivo también podría ser paralela?** Sí, cada fragmento se podría copiar por separado con su propio rango de bytes. No lo hicimos y sería una mejora posible; la división es poco tiempo frente al total.
- **¿Cómo se define el tamaño de cada fragmento?** Se divide el tamaño en bytes entre el número de partes y cada corte se mueve hasta el siguiente salto de línea para no partir un registro. Cada fragmento lleva la cabecera original.
- **¿Qué pasa si el archivo es muy pequeño o k·n es 1?** Si el número de partes es 1 no se divide y se procesa el archivo original.
- **¿Por qué un buffer local por trabajador?** Para tomar el bloqueo del archivo compartido pocas veces: cada trabajador acumula hasta 64 KB y entonces escribe un bloque, en vez de escribir línea por línea.
- **¿El orden de las filas en la salida se conserva?** No. Cada trabajador escribe sus bloques cuando termina, así que el orden entre fragmentos no está garantizado. Para filtrar y calcular estadísticas no importa; si importara habría que ordenar o escribir por fragmento.

### Código y POO

- **¿Qué pilares de la POO usaron?** Abstracción y herencia: `Procesador` es una clase abstracta y `Secuencial` y `Manager` la extienden. Polimorfismo: la aplicación llama a `ejecutar` sin saber cuál de las dos implementaciones usa. Encapsulamiento: el archivo compartido oculta su escritura sincronizada y cada trabajador su buffer local.
- **¿Dónde manejan excepciones?** En la lectura y escritura de archivos, en las líneas que no se pueden procesar (se registran en el log de errores y el programa sigue) y en el menú, que valida cada entrada del usuario. También se maneja el fin de entrada (EOF) para que el programa termine sin fallar.
- **¿Cómo garantizan que se borren los temporales?** Con un bloque `try/finally` alrededor de la división y las consultas, y además con un *shutdown hook* para el caso de que el proceso sea terminado.
- **¿Usaron alguna biblioteca externa?** No, solo la API del JDK. Las herramientas de medición y análisis (`Herramientas.java`) también son solo JDK.
- **¿Hay pruebas automáticas?** No tenemos pruebas unitarias. Lo que verificamos es que las 9 configuraciones (secuencial, plataforma y virtuales con k de 1 a 4) lean y acepten exactamente el mismo número de líneas sobre el archivo completo: 32,434,489 leídas y 19,126,536 aceptadas. Es mejor decirlo así que afirmar que hay pruebas que no existen.

### Datos y estadística

- **¿Cargan todo el archivo en memoria?** Depende del modo. Al filtrar no: cada trabajador procesa su fragmento línea por línea y escribe por bloques. En el modo de estadísticas se guardan los valores de las columnas elegidas, porque los cuartiles y percentiles necesitan todos los valores ordenados (con ordenamiento por mezcla). Con el archivo completo son 32 millones de valores por columna.
- **¿Cómo se calculan los cuartiles y percentiles?** Se ordenan los valores y se toma la posición correspondiente. Por eso, en modo estadísticas, guardan todos los valores.
- **¿La recompra baja con la posición porque los usuarios agregan primero lo habitual?** Es una interpretación, no algo que demuestren los datos. Solo vemos una asociación entre la posición y la proporción de recompra.
- **¿Qué tan confiable es la tasa en posiciones altas?** Menos: en la posición 50 solo hay 3,572 registros contra 3.2 millones en la posición 1, y el intervalo de confianza al 95 % pasa de ±0.05 a ±1.6 puntos.
- **¿Qué significa que el 1 % de los productos reúna el 42.8 % de las compras?** Que unos 500 de los 49,677 productos concentran casi la mitad de las compras. El archivo no trae nombres de producto; los nombres de los más comprados salen de `products.csv`, del mismo conjunto de datos.
- **¿Qué otros análisis harían?** Agrupar por pedido para ver la recompra según el tamaño del pedido, o relacionar productos con pasillos y departamentos usando los otros archivos del conjunto.

### Mediciones y resultados

- **¿Por qué sus tiempos no coinciden con una medición anterior más rápida?** Una primera medición, sin el buffer local y con otra configuración, no se pudo reproducir. Las cifras finales vienen de repeticiones intercaladas, con mediana y rango, en la workstation con los servicios detenidos.
- **¿Por qué mediana y no promedio?** Porque hubo corridas muy lejanas (por ejemplo una de 44 s en disco) que distorsionarían el promedio.
- **¿Cuántas repeticiones hicieron?** 7 en disco y 5 en memoria, con una corrida de calentamiento antes para que el archivo esté en la caché del sistema operativo.
- **¿Por qué probaron en RAM?** Para separar el costo de escribir a disco. Al pasar a memoria la mejor aceleración sube de 1.58x a 3.75x, lo que apoya que el disco es el límite principal.
- **Si el disco era el límite, ¿por qué en RAM tampoco llegan a 10x?** No lo aislamos. Posibles causas: el procesador tiene 6 núcleos físicos y 12 hilos lógicos, el ancho de banda de memoria y la escritura sincronizada. Son hipótesis; no las probamos.
- **¿Probaron en otra computadora?** No. Reportamos solo la workstation y lo decimos en las conclusiones.
- **¿Qué mejorarían?** Probar en más equipos, aislar las causas de la brecha en RAM, paralelizar la división del archivo y agregar pruebas automáticas.

### Uso y robustez

- **¿Se puede usar sin modificar el código?** Sí. La ruta del archivo, el modo, el tipo de hilo, k, las columnas y el criterio de filtro se piden desde el menú.
- **¿Qué pasa con las líneas mal formadas?** Se registran en el archivo de errores con el motivo y el programa continúa.
- **¿Qué pasa con un archivo vacío o sin cabecera?** El programa lo detecta y lanza una excepción con un mensaje claro («El archivo está vacío» o «Falta la cabecera»). No probamos todos los casos de archivos mal formados, así que conviene revisar cómo reacciona antes de la presentación.
- **¿Funciona en Windows y macOS?** El programa es Java puro, sin dependencias, así que debería funcionar. Lo probamos en macOS y en Linux (la workstation); en Windows no lo hemos probado.

## Notas

- La evaluación es individual y se pregunta a cualquier miembro, así que todos deben poder responder cualquiera de las preguntas anteriores.
- Si quieren repartir las diapositivas, una división natural es 1 a 7 para quien explique el diseño y 8 a 12 para quien explique resultados y datos.
