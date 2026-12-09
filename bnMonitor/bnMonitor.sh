#!/bin/bash

# Directorio del proyecto: BNMONITOR_HOME si está definida; si no, el directorio donde
# vive este script (resolviendo symlinks), sin importar desde dónde se invoque.
BNMONITOR_HOME="${BNMONITOR_HOME:-$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")}"
cd "$BNMONITOR_HOME" || { echo "ERROR: no se pudo entrar a $BNMONITOR_HOME" >&2; exit 1; }

if [ ! -f config/application.properties ]; then
    echo "config/application.properties no existe, generándolo..."
    bash ./generate-config.sh || exit 1
fi

java -Dfile.encoding=UTF-8 -jar target/bnmonitor-1.0.0.jar "$@"
