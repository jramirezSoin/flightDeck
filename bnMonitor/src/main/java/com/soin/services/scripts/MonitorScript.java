package com.soin.services.scripts;

import com.soin.config.MonitorContext;

/**
 * Un comando de monitoreo de bnMonitor. Cada implementación ejecuta su script remoto
 * (que vive en server.script.dir) en el clúster y muestra la salida.
 */
public interface MonitorScript {

    /**
     * @return true si se ejecutó bien en todos los hosts; false si falló en alguno
     *         (el motivo ya queda en el log)
     */
    boolean execute(MonitorContext context) throws Exception;
}
