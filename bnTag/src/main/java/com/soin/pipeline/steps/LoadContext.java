package com.soin.pipeline.steps;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.config.Config;
import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;

public class LoadContext implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(LoadContext.class.getName());

    /** Devuelve el valor de una propiedad obligatoria o falla nombrándola. */
    private static String required(String key) {
        String value = Config.prop.getProperty(key);

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(
                "Falta la propiedad requerida '" + key + "' en application.properties");
        }

        return value.trim();
    }

    @Override
    @SuppressWarnings("UseSpecificCatch")
    public StepResult execute(PipelineContext context) {

        try {

            LOG.info("Cargando contexto...");

            Config.loadProperties();

            context.setOsbPath(required("osb.dir"));
            context.setSoaPath(required("soa.dir"));
            context.setLocalFile(required("dest.jar.dir"));
            context.setReleaseDir(required("dest.release.dir"));
            context.setHost(required("server.host"));
            context.setUsername(required("server.user"));
            context.setPrivateKey(required("server.key"));
            context.setRemoteFile(required("server.remote.path"));
            context.setScriptDir(required("server.script.dir"));

            String port = required("server.port");
            try {
                context.setPort(Integer.parseInt(port));
            } catch (NumberFormatException e) {
                throw new IllegalStateException(
                    "server.port inválido: '" + port + "' (debe ser un número)");
            }

            // Opcional: si no se define, no se verifica la huella del servidor SSH
            String knownHosts = Config.prop.getProperty("server.known.hosts");
            if (knownHosts != null && !knownHosts.trim().isEmpty()) {
                context.setKnownHosts(knownHosts.trim());
            }

            LOG.info("OSB Path: " + context.getOsbPath());
            LOG.info("SOA Path: " + context.getSoaPath());
            LOG.info("Local File: " + context.getLocalFile());
            LOG.info("Host: " + context.getHost() + ":" + context.getPort());
            LOG.info("Script Dir: " + context.getScriptDir());
            LOG.info("Username: " + context.getUsername());
            LOG.info("Remote File: " + context.getRemoteFile());
            LOG.info("Contexto cargado correctamente");

            return StepResult.success("Contexto cargado correctamente");

        } catch (Exception e) {

            return StepResult.failed(
                "Error cargando contexto: " + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

}
