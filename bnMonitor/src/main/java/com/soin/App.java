package com.soin;

import java.util.logging.Level;
import java.util.logging.Logger;

import com.soin.config.MonitorContext;
import com.soin.logging.Logging;
import com.soin.services.scripts.CheckAccess;
import com.soin.services.scripts.MonitorScript;

/**
 * Punto de entrada de bnMonitor: recibe el nombre de un comando de monitoreo, lo ejecuta
 * en el clúster y muestra su salida. Termina con exit code 1 si los parámetros son
 * inválidos o el comando falla en algún host.
 */
public class App {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private static void printUsage() {
        System.out.println("Uso: bnMonitor.sh -checkAccess <yyyy-mm-dd> <hh:mm:ss>");
        System.out.println("-checkAccess <fecha> <hora>: Ejecuta checkAccess.sh en ambos hosts con la fecha y hora indicadas");
    }

    private static void fail(String message) {
        LOG.severe(message);
        printUsage();
        System.exit(1);
    }

    public static void main(String[] args) {

        Logging.configure();

        try {

            if (args.length == 0) {
                fail("No se especificó el comando a ejecutar");
            }

            MonitorScript script = null;

            switch (args[0]) {

                case "-checkAccess":
                    if (args.length != 3) {
                        fail("-checkAccess requiere fecha (yyyy-mm-dd) y hora (hh:mm:ss)");
                    }
                    try {
                        script = new CheckAccess(args[1], args[2]);
                    } catch (IllegalArgumentException e) {
                        fail(e.getMessage());
                    }
                    break;

                default:
                    fail("Comando desconocido: " + args[0]);
            }

            MonitorContext context = new MonitorContext();

            if (!MonitorContext.execute(context)) {
                System.exit(1);
            }

            if (!script.execute(context)) {
                System.exit(1);
            }

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Error inesperado", e);
            System.exit(1);
        }
    }
}
