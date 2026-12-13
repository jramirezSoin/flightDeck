package com.soin.pipeline.steps;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
//import com.soin.services.osb.CreateOSB;
import com.soin.services.util.CreateProject;
import com.soin.services.util.ProjectType;

public class CreateOSBStep implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(CreateOSBStep.class.getName());

    @Override
    @SuppressWarnings("UseSpecificCatch")
    public StepResult execute(PipelineContext context) {
        try {

            Path carpeta = Paths.get(context.getOsbPath() + "/" + context.getArchivo());

            if (Files.isDirectory(carpeta)) {
                return StepResult.failed("OSB ya existe en " + context.getOsbPath() + ", no se creará nuevamente");
            }

            LOG.info("Creando OSB en " + context.getOsbPath() + "...");
            //CreateOSB.create(context.getArchivo(),String.valueOf(context.getDvmNumber()), carpeta, context.isRest());
            CreateProject.create(ProjectType.OSB, context.getArchivo(), String.valueOf(context.getDvmNumber()), carpeta, context.isRest());

            return StepResult.success("OSB creado correctamente en " + context.getOsbPath());

        } catch (Exception e) {
            return StepResult.failed(
                "Error creando OSB en " + context.getOsbPath() + ": "
                + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

}
