package com.soin.services.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;


public class CreateProject {

    private static final String PLACEHOLDER_NAME = "{NAME}";
    private static final String PLACEHOLDER_SNAME = "{SNAME}";
    private static final String PLACEHOLDER_LOWER_NAME = "{name}";
    private static final String PLACEHOLDER_LOWER_SNAME = "{sname}";
    private static final String PLACEHOLDER_DVMNUMBER = "{DVMNUMBER}";
    
    public static void create(ProjectType projectType, String projectName, Path destination, boolean isRest) throws IOException {
        create(projectType, projectName, null, destination, isRest);
    }

    public static void create(ProjectType projectType, String projectName, String dvmNumber, Path destination, boolean isRest) throws IOException {

        String TEMPLATE_PATH = "/templates/BNCR_" + projectType.getType() + "_template_general_v1";

        Files.createDirectories(Paths.get(System.getProperty("java.io.tmpdir")));
        Path tempDirectory = Files.createTempDirectory(projectType.getType().toLowerCase() + "-template-");

        try {
            copyResourceDirectory(TEMPLATE_PATH, tempDirectory, isRest);

            Files.walkFileTree(tempDirectory, new SimpleFileVisitor<Path>() {

                @Override
                public FileVisitResult visitFile(
                        Path file, BasicFileAttributes attrs) throws IOException {

                    Path relativePath = tempDirectory.relativize(file);
                    Path renamed = replaceName(relativePath, projectName, projectType, dvmNumber);
                    Path target = destination.resolve(renamed);

                    Files.createDirectories(target.getParent());

                    byte[] content = Files.readAllBytes(file);

                    if (isTextFile(content)) {
                        String text = new String(content, StandardCharsets.UTF_8);
                        text = replacePlaceholders(text, projectName, projectType, dvmNumber);

                        Files.write(target, text.getBytes(StandardCharsets.UTF_8));
                    } else {
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                    }

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult preVisitDirectory(
                        Path dir, BasicFileAttributes attrs) throws IOException {

                    Path relative = tempDirectory.relativize(dir);
                    Path renamed = replaceName(relative, projectName, projectType, dvmNumber);

                    Files.createDirectories(destination.resolve(renamed));

                    return FileVisitResult.CONTINUE;
                }
            });

        } finally {
            deleteDirectory(tempDirectory);
        }
    }

    private static String replacePlaceholders(String value, String projectName, ProjectType projectType, String dvmNumber) {
        return value
                .replace(PLACEHOLDER_NAME, projectName)
                .replace(PLACEHOLDER_DVMNUMBER, (dvmNumber == null) ? "1" : dvmNumber)
                .replace(PLACEHOLDER_SNAME, projectName.replace("BNCR_" + projectType.getType() + "_", ""))
                .replace(PLACEHOLDER_LOWER_NAME, projectName.toLowerCase(java.util.Locale.ROOT))
                .replace(PLACEHOLDER_LOWER_SNAME, projectName.replace("BNCR_" + projectType.getType() + "_", "").toLowerCase(java.util.Locale.ROOT));
    }

    private static void copyResourceDirectory(String resourcePath, Path destination, boolean isRest) throws IOException {

        String indexPath = resourcePath + "/template.index";

        try (InputStream input = CreateProject.class.getResourceAsStream(indexPath)) {

            if (input == null) {
                throw new IOException(
                        "No se encontró el índice del template: " + indexPath);
            }

            String[] entries = new String(readFully(input),
                    StandardCharsets.UTF_8).split("\\r?\\n");

            for (String entry : entries) {
                entry = entry.trim();

                if (entry.isEmpty()) {
                    continue;
                }

                if(!isRest && (entry.endsWith(".wadl") || entry.endsWith("_REST_v1.proxy"))){
                    continue;
                }

                String resource = resourcePath + "/" + entry;
                Path output = destination.resolve(entry);

                if (entry.endsWith("/")) {
                    Files.createDirectories(output);
                } else {
                    try (InputStream file = CreateProject.class.getResourceAsStream(resource)) {

                        if (file == null) {
                            throw new IOException(
                                    "No se encontró el recurso: " + resource);
                        }

                        Files.createDirectories(output.getParent());
                        Files.copy(file, output,
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }

    private static boolean isTextFile(byte[] content) {
        // Evita tratar archivos binarios como texto.
        int limit = Math.min(content.length, 8192);

        for (int i = 0; i < limit; i++) {
            if (content[i] == 0) {
                return false;
            }
        }

        return true;
    }

    private static Path replaceName(Path relative, String projectName, ProjectType projectType, String dvmNumber) {
        Path result = relative.getRoot();

        for (Path part : relative) {
            String name = replacePlaceholders(part.toString(), projectName, projectType, dvmNumber);

            result = result == null
                    ? Paths.get(name)
                    : result.resolve(name);
        }

        return result == null ? Paths.get("") : result;
    }

    private static byte[] readFully(InputStream input) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();

        byte[] data = new byte[8192];
        int bytesRead;

        while ((bytesRead = input.read(data)) != -1) {
            buffer.write(data, 0, bytesRead);
        }

        return buffer.toByteArray();
    }

    private static void deleteDirectory(Path directory)
            throws IOException {

        if (!Files.exists(directory)) {
            return;
        }

        Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(
                    Path file, BasicFileAttributes attrs)
                    throws IOException {

                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(
                    Path dir, IOException exc) throws IOException {

                if (exc != null) {
                    throw exc;
                }

                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
