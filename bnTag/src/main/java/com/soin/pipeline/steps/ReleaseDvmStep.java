package com.soin.pipeline.steps;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.release.ReleaseHistory;

/**
 * Al crear un OSB como parte de una HU (--create --release), copia el XML de DVM generado a
 * <release>/DVMs/<nombre>_<OSB>.xml. Va al final del pipeline para copiar solo si el OSB se creó.
 * El nombre lleva el del OSB para que varios OSB de la misma HU no se pisen.
 */
public class ReleaseDvmStep implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(ReleaseDvmStep.class.getName());

    private static final String DVM_DIR = "DVMs";

    @Override
    @SuppressWarnings("UseSpecificCatch")
    public StepResult execute(PipelineContext context) {
        String release = context.getRelease();
        if (release == null || release.isEmpty()) {
            return StepResult.skipped("No se indicó --release; el XML de DVM no se agrega a ningún release");
        }
        if (context.getDvmXmlFile() == null) {
            return StepResult.skipped("No se generó el XML de DVM; no hay nada que agregar al release");
        }

        try {
            Path origen = Paths.get(context.getDvmXmlFile());
            String original = origen.getFileName().toString();
            String base = original.toLowerCase().endsWith(".xml")
                    ? original.substring(0, original.length() - ".xml".length())
                    : original;

            Path carpeta = Paths.get(context.getReleaseDir(), release, DVM_DIR);
            Files.createDirectories(carpeta);
            Path destino = carpeta.resolve(base + "_" + context.getArchivo() + ".xml");
            Files.copy(origen, destino, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("XML de DVM copiado a " + destino);

            ReleaseHistory.recordInstall(context.getReleaseDir(), release, "DVM", context.getArchivo(), destino);
            return StepResult.success("XML de DVM agregado al release en " + destino);

        } catch (Exception e) {
            return StepResult.failed("Error agregando el XML de DVM al release: "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }
}
