package com.soin.services.scripts;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.soin.config.MonitorContext;
import com.soin.services.ssh.SshCommand;

/** Ejecuta checkAccess.sh en ambos hosts con la fecha (dd/mm/yyyy) y hora (hh:mm:ss) dadas. */
public class CheckAccess implements MonitorScript {

    private static final Logger LOG = Logger.getLogger(CheckAccess.class.getName());

    /** Nombre del script remoto dentro de server.script.dir. */
    private static final String SCRIPT = "checkAccess.sh";

    // STRICT: rechaza fechas inexistentes como 31/02/2026 (uuuu porque STRICT no admite yyyy sin era)
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private final String fecha;
    private final String hora;

    /** @throws IllegalArgumentException si la fecha no es dd/mm/yyyy o la hora no es hh:mm:ss válidas */
    public CheckAccess(String fecha, String hora) {
        try {
            LocalDate.parse(fecha, DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Fecha inválida: '" + fecha + "' (formato dd/mm/yyyy)");
        }
        try {
            LocalTime.parse(hora, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Hora inválida: '" + hora + "' (formato hh:mm:ss)");
        }
        this.fecha = fecha;
        this.hora = hora;
    }

    @Override
    public boolean execute(MonitorContext context) {

        String command = "sh " + context.getScriptDir() + SCRIPT + " "
                + SshCommand.shellQuote(fecha) + " " + SshCommand.shellQuote(hora);

        boolean allOk = true;

        for (String host : context.getHosts()) {

            LOG.info("===== " + host + " =====");
            LOG.info("Comando SSH: " + command);

            try {
                SshCommand.Result result = SshCommand.run(
                        host,
                        context.getPort(),
                        context.getUsername(),
                        context.getPrivateKey(),
                        context.getKnownHosts(),
                        command);

                if (result.getExitCode() != 0) {
                    allOk = false;
                    LOG.severe(host + ": " + SCRIPT + " terminó con exit code " + result.getExitCode());
                }

            } catch (Exception e) {
                // Un host caído no debe impedir consultar el otro del clúster
                allOk = false;
                LOG.log(Level.SEVERE, host + ": no se pudo ejecutar " + SCRIPT, e);
            }
        }

        return allOk;
    }
}
