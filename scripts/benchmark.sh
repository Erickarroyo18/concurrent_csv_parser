#!/usr/bin/env bash
# Benchmark de la aplicación real (secuencial vs hilos de plataforma/virtuales, variando k).
# Uso: scripts/benchmark.sh <dataset.csv> [repeticiones=5] [criterio="col4 = 1"] [salida.csv]
# Cada repetición recorre TODAS las configuraciones (orden intercalado) para repartir
# el efecto de la caché de disco. Tiempo total = division + procesamiento + limpieza.
set -euo pipefail

DATASET=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
REPS=${2:-5}
CRITERIO=${3:-col4 = 1}
RAIZ=$(cd "$(dirname "$0")/.." && pwd)
SALIDA=${4:-$RAIZ/resultados/bench/benchmark_$(date +%s).csv}
KS=${KS:-"1 2 3 4"}

TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
javac -encoding UTF-8 -d "$TMP/cls" $(find "$RAIZ/concurrent-csv-processor/src/main" -name '*.java')
mkdir -p "$(dirname "$SALIDA")" "$TMP/run"
echo "config,k,rep,division_s,procesamiento_s,limpieza_s,total_s,lineas,aceptadas" > "$SALIDA"

# Una corrida: $1=etiqueta $2=k ("-" = secuencial) $3=virtuales(s/n)
corrida() {
  local entrada
  if [ "$2" = "-" ]; then
    entrada="s\n$DATASET\nn\n1\n*\n$CRITERIO\n0\n"
  else
    entrada="s\n$DATASET\ns\n$3\n$2\n1\n*\n$CRITERIO\n0\n"
  fi
  local out
  out=$(cd "$TMP/run" && printf "$entrada" | java -cp "$TMP/cls" mx.unam.App 2>&1)
  rm -rf "$TMP/run"/resultados "$TMP"/run/temp_chunks_*
  local div proc lim lin acep
  div=$(grep -oE 'Division: [0-9.]+' <<<"$out" | grep -oE '[0-9.]+$' || echo 0)
  lim=$(grep -oE 'Limpieza: [0-9.]+' <<<"$out" | grep -oE '[0-9.]+$' || echo 0)
  proc=$(grep -oE 'Tiempo: [0-9.]+' <<<"$out" | grep -oE '[0-9.]+$')
  lin=$(grep -oE 'Leidas: [0-9]+' <<<"$out" | grep -oE '[0-9]+$')
  acep=$(grep -oE 'Aceptadas: [0-9]+' <<<"$out" | grep -oE '[0-9]+$')
  local total; total=$(awk -v a="$div" -v b="$proc" -v c="$lim" 'BEGIN{printf "%.6f", a+b+c}')
  echo "$1,$2,$4,$div,$proc,$lim,$total,$lin,$acep" >> "$SALIDA"
  echo "  $1 k=$2 rep=$4: total=${total}s (proc=${proc}s)"
}

# Calentamiento: lleva el dataset a la caché del SO antes de medir.
echo "Calentamiento..."; corrida secuencial - n 0 >/dev/null; sed -i.bak '$d' "$SALIDA"; rm -f "$SALIDA.bak"

for rep in $(seq 1 "$REPS"); do
  echo "Repeticion $rep/$REPS"
  corrida secuencial - n "$rep"
  for k in $KS; do corrida platform "$k" n "$rep"; done
  for k in $KS; do corrida virtual  "$k" s "$rep"; done
done

echo; echo "Resumen (segundos, total = division + procesamiento + limpieza):"
awk -F, 'NR>1{key=$1","$2; n[key]++; v[key,n[key]]=$7; p[key,n[key]]=$5}
 END{printf "%-10s %-3s %8s %8s %8s %10s\n","config","k","min","mediana","max","proc_med"
 for(key in n){c=n[key]; for(i=1;i<=c;i++){a[i]=v[key,i]; b[i]=p[key,i]}
  for(i=1;i<=c;i++)for(j=i+1;j<=c;j++){if(a[j]<a[i]){t=a[i];a[i]=a[j];a[j]=t} if(b[j]<b[i]){t=b[i];b[i]=b[j];b[j]=t}}
  m=(c%2)?a[(c+1)/2]:(a[c/2]+a[c/2+1])/2; pm=(c%2)?b[(c+1)/2]:(b[c/2]+b[c/2+1])/2
  split(key,kk,","); printf "%-10s %-3s %8.3f %8.3f %8.3f %10.3f\n",kk[1],kk[2],a[1],m,a[c],pm}}' "$SALIDA" | sort -k1,1 -k2,2n
echo "CSV con todas las corridas: $SALIDA"
