#!/bin/bash
# Genera config/application.properties a partir de config/application.properties.tpl
# usando variables de ambiente (los datos personales no se versionan).
#
# Variables requeridas:
#   BN_WIN_USER      usuario de Windows; si no se define se usa USERNAME
#   SOA_HOSTNAME1    primer nodo del clúster
#   SOA_HOSTNAME2    segundo nodo del clúster
#
# Uso: ./generate-config.sh
# Para regenerar: borrar config/application.properties y volver a ejecutar.

cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")" || exit 1

TPL="config/application.properties.tpl"
OUT="config/application.properties"

export BN_WIN_USER="${BN_WIN_USER:-$USERNAME}"

missing=0
for v in BN_WIN_USER SOA_HOSTNAME1 SOA_HOSTNAME2; do
    if [ -z "${!v}" ]; then
        echo "ERROR: falta la variable de ambiente $v" >&2
        missing=1
    fi
done
[ "$missing" -eq 0 ] || exit 1

if [ ! -f "$TPL" ]; then
    echo "ERROR: no existe la plantilla $TPL" >&2
    exit 1
fi

# Se escribe a un temporal para no dejar un archivo a medias si algo falla.
envsubst '$BN_WIN_USER $SOA_HOSTNAME1 $SOA_HOSTNAME2' < "$TPL" > "$OUT.tmp" \
    && mv "$OUT.tmp" "$OUT" \
    || { rm -f "$OUT.tmp"; echo "ERROR: no se pudo generar $OUT" >&2; exit 1; }

echo "Generado $OUT"
