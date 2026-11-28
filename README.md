# Prototipo de lectura CSV con Java 17

Desde la raíz del repositorio, con Docker y Docker Compose activos:

```sh
docker compose run --rm java /workspace/examples/orders.csv 4
docker compose run --rm java --test
```

Compose usa `eclipse-temurin:17-jdk`, compila con `javac` y monta el repositorio en modo de solo lectura. No hace falta instalar Java ni Maven en el equipo. El argumento numérico indica el máximo de fragmentos e hilos; si se omite, se usan los procesadores disponibles para la JVM dentro de Docker.

Para probar Instacart, descarga y descomprime [`order_products__prior.csv`](https://www.kaggle.com/datasets/psparks/instacart-market-basket-analysis), guárdalo en `data/` y ejecuta:

```sh
# Divisor general: reconoce registros multilínea entre comillas.
docker compose run --rm java /workspace/data/order_products__prior.csv 4
# Divisor rápido: solo para CSV que se sabe que tienen un registro por línea.
docker compose run --rm java /workspace/data/order_products__prior.csv 4 --ranges
# Comprobación adicional, fuera del tiempo reportado.
docker compose run --rm java /workspace/data/order_products__prior.csv 4 --ranges --verify
```

El prototipo hace la misma tarea en ambos modos: contar registros y bytes de datos, sin el encabezado. En modo concurrente, el manager divide el original en archivos temporales y cada worker abre su propio fragmento. Con `--ranges`, el manager ajusta los cortes a límites de línea y el pool copia los rangos simultáneamente antes de la etapa de lectura. Este modo no detecta si un salto de línea pertenece a un campo entrecomillado: si no se conoce el formato del archivo, usa el divisor general. La salida muestra el tiempo secuencial, el de división, el del pool y el **total concurrente** (incluye borrar los temporales). `--verify` comprueba que los fragmentos concatenados reproducen exactamente los bytes de datos del original.

Esta prueba no filtra ni exporta registros todavía. Espera CSV UTF-8 sin BOM, separado por comas y con encabezado; si detecta comillas mal formadas, detiene la corrida. No valida el número de campos. Las pruebas verifican que la división conserva los bytes y que cada fragmento se puede leer por separado.

Las cifras de una sola corrida son orientativas. El orden de los modos es fijo, la caché puede influir y, en Docker Desktop, el montaje del archivo original y los temporales del contenedor pueden tener costos de E/S distintos. No usen el tiempo del pool por sí solo como evidencia de que el modo concurrente es más rápido.
