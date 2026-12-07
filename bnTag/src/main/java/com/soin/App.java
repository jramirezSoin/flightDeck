package com.soin;

import java.util.logging.Level;
import java.util.logging.Logger;

import com.soin.logging.Logging;
import com.soin.pipeline.Pipeline;
import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.steps.*;

/**
 * Punto de entrada de bnTag: arma el pipeline según los parámetros y lo ejecuta.
 * Termina con exit code 1 si los parámetros son inválidos o algún paso falla.
 */
public class App {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private static void printUsage() {
        System.out.println("Uso: bntag.sh -osb <OSB name> [--project] [--skipCompile] [--skipImport]");
        System.out.println("     bntag.sh -osb <OSB name> --create [--rest] [--dvmArea <area> [--dvmComplexity <simple|complex|ramificado>] [--release <HU>]]");
        System.out.println("     bntag.sh -soa <SOA name> [--skipImport]");
        System.out.println("     bntag.sh (-osb <OSB name> | -soa <SOA name>) --release <release>");
        System.out.println("     bntag.sh --release <release> [--description <texto>]");
        System.out.println("-osb <nombre>: Proyecto OSB a procesar");
        System.out.println("-soa <nombre>: Proyecto SOA a procesar");
        System.out.println("--project: Indica que se está ejecutando un OSB completo y no solo resources individuales de git status");
        System.out.println("--skipCompile: Omite la compilación durante la ejecución");
        System.out.println("--skipImport: Omite la importación durante la ejecución");
        System.out.println("--create: Crea un proyecto OSB nuevo en el workspace local a partir de la plantilla");
        System.out.println("--rest: Con --create, incluye el ProxyService REST");
        System.out.println("--dvmArea: Con --create, área de aplicación de la DVM (si falta, no se genera el XML de DVM)");
        System.out.println("--dvmComplexity: Con --dvmArea, complejidad de la DVM: simple (por defecto), complex o ramificado");
        System.out.println("--release: sin -osb/-soa crea el release (con control/release.json); con -osb/-soa el release debe existir y se copia el JAR instalado a JARs/OSB o JARs/SOA; con -osb --create --dvmArea el release debe existir y el XML de DVM generado se copia a DVMs/");
        System.out.println("--description: Con --release (sin -osb/-soa), descripción que se guarda en release.json");
    }

    private static void fail(String message) {
        LOG.severe(message);
        printUsage();
        System.exit(1);
    }

    public static void main(String[] args) {

        Logging.configure();

        PipelineContext context = new PipelineContext();
        boolean hasDescription = false;

        try {

            for (int i = 0; i < args.length; i++) {

                switch (args[i]) {

                    case "-osb":
                        if (i + 1 >= args.length) {
                            fail("Falta el nombre del OSB después de -osb");
                        }
                        context.setOSB(true);
                        context.setArchivo(args[++i]);
                        break;

                    case "-soa":
                        if (i + 1 >= args.length) {
                            fail("Falta el nombre del SOA después de -soa");
                        }
                        context.setSOA(true);
                        context.setArchivo(args[++i]);
                        break;

                    case "--project":
                        context.setProject(true);
                        break;

                    case "--skipCompile":
                        context.setCompile(false);
                        break;

                    case "--skipImport":
                        context.setImport(false);
                        break;

                    case "--create":
                        context.setCreate(true);
                        break;
                    
                    case "--release":
                        if (i + 1 >= args.length) {
                            fail("Falta el valor después de --release");
                        }
                        context.setRelease(args[++i]);
                        break;

                    case "--description":
                        if (i + 1 >= args.length) {
                            fail("Falta el valor después de --description");
                        }
                        context.setReleaseDescription(args[++i]);
                        hasDescription = true;
                        break;

                    case "--rest":
                        context.setRest(true);
                        break;

                    case "--dvmArea":
                        if (i + 1 >= args.length) {
                            fail("Falta el valor después de --dvmArea");
                        }
                        context.setDvmArea(args[++i]);
                        break;

                    case "--dvmComplexity": {
                        if (i + 1 >= args.length) {
                            fail("Falta el valor después de --dvmComplexity");
                        }
                        String complexity = args[++i].toLowerCase(java.util.Locale.ROOT);
                        if (!complexity.equals("simple") && !complexity.equals("complex") && !complexity.equals("ramificado")) {
                            fail("--dvmComplexity debe ser simple, complex o ramificado");
                        }
                        context.setDvmComplexity(complexity);
                        break;
                    }

                    default:
                        fail("Parámetro desconocido: " + args[i]);
                }
            }

            if (context.isOSB() && context.isSOA()) {
                fail("No se puede usar -osb y -soa en la misma ejecución");
            }

            if (hasDescription && ("".equals(context.getRelease()) || context.isOSB() || context.isSOA())) {
                fail("--description solo aplica al crear el release (--release sin -osb/-soa)");
            }

            if (context.isCreate() && !"".equals(context.getRelease())) {
                if (!context.isOSB()) {
                    fail("--release con --create solo aplica a -osb");
                }
                if (context.getDvmArea() == null || context.getDvmArea().trim().isEmpty()) {
                    fail("--release con --create requiere --dvmArea (el XML de DVM es lo que se agrega al release)");
                }
            }

            Pipeline pipeline = new Pipeline();

            if (context.isSOA() && context.isCreate()) {
                pipeline
                    .addStep(new LoadContext())
                    .addStep(new CreateSOAStep());
            } 
            else if (context.isSOA()) {
                pipeline
                    .addStep(new LoadContext())
                    .addStep(new UploadFileStep(DeployTarget.SOA))
                    .addStep(new ImportStep(DeployTarget.SOA))
                    .addStep(new ReleaseStep(DeployTarget.SOA))
                    .addStep(new ValidationStep());
            }
            else if (context.isOSB() && context.isCreate()) {
                // Con --release (HU): se verifica el release al inicio y al final se copia el XML de DVM a DVMs/.
                boolean conRelease = !"".equals(context.getRelease());
                pipeline.addStep(new LoadContext());
                if (conRelease) {
                    pipeline.addStep(new CheckReleaseStep());
                }
                pipeline
                    .addStep(new CheckDVMStep())
                    .addStep(new UploadFileStep(DeployTarget.DVM))
                    .addStep(new ImportStep(DeployTarget.DVM))
                    .addStep(new CreateOSBStep());
                if (conRelease) {
                    pipeline.addStep(new ReleaseDvmStep());
                }
            }
            else if (context.isOSB()) {
                pipeline
                    .addStep(new LoadContext())
                    .addStep(new GitStatusStep())
                    .addStep(new OSBCompile())
                    .addStep(new UploadFileStep(DeployTarget.OSB))
                    .addStep(new ImportStep(DeployTarget.OSB))
                    .addStep(new ReleaseStep(DeployTarget.OSB))
                    .addStep(new ValidationStep());
            } else if (!"".equals(context.getRelease())){
                pipeline
                    .addStep(new LoadContext())
                    .addStep(new ReleaseStep());
            } else {
                fail("No se especificó ni un OSB ni un SOA para ejecutar el pipeline");
            }

            if (!pipeline.execute(context)) {
                System.exit(1);
            }

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Error inesperado", e);
            System.exit(1);
        }
    }
}
