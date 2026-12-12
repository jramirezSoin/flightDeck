package com.soin.pipeline.steps;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.release.ReleaseInfo;

/**
 * Al crear un OSB como parte de una HU (--create --release), verifica al inicio que el release exista,
 * antes de tocar el servidor o el workspace: así no queda un OSB creado que no se pueda repetir.
 */
public class CheckReleaseStep implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(CheckReleaseStep.class.getName());

    @Override
    public StepResult execute(PipelineContext context) {
        String release = context.getRelease();
        if (release == null || release.isEmpty()) {
            return StepResult.skipped("No se indicó --release; no se verifica ningún release");
        }

        LOG.info("Verificando que el release " + release + " exista en " + context.getReleaseDir());
        if (!ReleaseInfo.exists(context.getReleaseDir(), release)) {
            return StepResult.failed("El release " + release + " no existe en "
                    + context.getReleaseDir() + "; créalo primero con --release " + release);
        }
        return StepResult.success("Release " + release + " verificado");
    }
}
