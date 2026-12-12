package com.soin.pipeline.steps;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.ssh.SshCommand;

/** Ejecuta en el servidor el script que importa el OSB o SOA (según el DeployTarget). */
public class ImportStep implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(ImportStep.class.getName());

    private final DeployTarget target;

    public ImportStep(DeployTarget target) {
        this.target = target;
    }

    @Override
    public StepResult execute(PipelineContext context) {
        if (!context.isImport()) {
            return StepResult.skipped("Import de " + target.label() + " no ejecutado porque se indicó --skipImport");
        }

        String skipReason = target.skipReason(context);
        if (skipReason != null) {
            return StepResult.skipped(skipReason);
        }

        try {
            LOG.info("Ejecutando script SSH...");

            String command = "sh " + context.getScriptDir() + target.script() + " "
                    + SshCommand.shellQuote(target.scriptArgument(context));
            LOG.info("Comando SSH: " + command);

            SshCommand.execute(
                    context.getHost(),
                    context.getPort(),
                    context.getUsername(),
                    context.getPrivateKey(),
                    context.getKnownHosts(),
                    command);

            return StepResult.success("Script SSH ejecutado correctamente");

        } catch (Exception e) {
            return StepResult.failed("Error ejecutando script SSH: "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

}
