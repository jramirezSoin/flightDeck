#Plantilla de application.properties. NO editar application.properties a mano:
#se genera con generate-config.sh a partir de variables de ambiente.
#Variables: BN_WIN_USER, SOA_HOSTNAME1, SOA_HOSTNAME2

#Clave de acceso a servidor linux
server.key=C:/Users/${BN_WIN_USER}/Documents/id_rsa

#Nodos del clúster: los scripts se ejecutan en ambos (se puede limitar con --host1/--host2)
server.host1=${SOA_HOSTNAME1}
server.host2=${SOA_HOSTNAME2}
server.port=22
server.user=oracle

#directorio remoto donde estan los scripts de monitoreo
server.script.dir=/u01/scripts/monitor/

#OPCIONAL. Guarda el log tambien en un archivo (se agrega al final en cada ejecucion).
#Si no se define, el log sale solo por consola. Se crean los directorios que falten.
#log.file=C:/Users/${BN_WIN_USER}/Documents/bnmonitor/bnmonitor.log

#OPCIONAL. Archivo known_hosts para verificar la huella del servidor SSH.
#Si no se define NO se verifica (StrictHostKeyChecking=no). Para activarla, registrar
#cada host una vez (ssh-keyscan <host> >> <ruta>) y descomentar:
#server.known.hosts=C:/Users/${BN_WIN_USER}/.ssh/known_hosts
