package com.example;

import com.example.dto.AmazonGetFileDTO;
import com.example.dto.ResultadoBusquedaMultiple;
import com.example.entity.RepositorioArchivo;
import com.example.facade.AmazonS3Facade;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.runtime.QuarkusApplication;
import io.quarkus.runtime.annotations.QuarkusMain;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

/**
 * Modo consola: permite descargar los archivos directamente desde
 * Oracle + S3 sin pasar por el backend/endpoint de /detalle ni por
 * ningun token de sesion. Se ejecuta con:
 *   java -jar target/quarkus-app/quarkus-run.jar
 */
@QuarkusMain
public class ConsoleMain implements QuarkusApplication {

    protected static final Logger logger = Logger.getLogger(ConsoleMain.class);

    @Inject
    AmazonS3Facade amazonS3Facade;

    @Inject
    ConsoleQueryService consoleQueryService;

    @Override
    public int run(String... args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=====================================================");
        System.out.println(" Descarga de archivos de inscripcion (modo consola)");
        System.out.println("=====================================================");

        while (true) {
            System.out.println();
            System.out.println("Que desea descargar?");
            System.out.println("  1) Los archivos de UNA PERSONA (CUIL + Instancia + Inscripcion)");
            System.out.println("  2) TODOS los archivos de una INSTANCIA SEDE");
            System.out.println("  3) TODOS los archivos de una INSCRIPCION");
            System.out.println("  4) Descargar MULTIPLES CUIL (misma Instancia + Inscripcion)");
            System.out.print("Opcion (1/2/3/4): ");
            String opcion = leerLinea(scanner);

            List<RepositorioArchivo> files = null;
            String nombreZip = null;
            List<String> cuilsSinArchivos = null;
            Long instanciaError = null;
            Long inscripcionError = null;

            try {
                switch (opcion) {
                    case "1": {
                        System.out.print("CUIL / documento (solo numeros): ");
                        String cuil = leerLinea(scanner);
                        Long instancia = pedirLong(scanner, "ID de Instancia: ");
                        Long inscripcion = pedirLong(scanner, "ID de Inscripcion: ");
                        if (instancia == null || inscripcion == null) continue;

                        AmazonGetFileDTO dto = new AmazonGetFileDTO();
                        dto.setCuil(cuil);
                        dto.setInstancia(instancia);
                        dto.setInscripcion(inscripcion);
                        dto.setFileName("");

                        files = consoleQueryService.porPersona(dto);
                        nombreZip = "cuil-" + cuil + "-inscripcion-" + inscripcion + ".zip";
                        break;
                    }
                    case "2": {
                        Long instanciaSedeId = pedirLong(scanner, "ID de Instancia Sede: ");
                        if (instanciaSedeId == null) continue;
                        files = consoleQueryService.porInstanciaSede(instanciaSedeId);
                        nombreZip = "instanciaSede-" + instanciaSedeId + ".zip";
                        break;
                    }
                    case "3": {
                        Long inscripcionId = pedirLong(scanner, "ID de Inscripcion: ");
                        if (inscripcionId == null) continue;
                        files = consoleQueryService.porInscripcion(inscripcionId);
                        nombreZip = "inscripcion-" + inscripcionId + ".zip";
                        break;
                    }
                    case "4": {
                        Long instancia = pedirLong(scanner, "ID de Instancia: ");
                        Long inscripcion = pedirLong(scanner, "ID de Inscripcion: ");
                        if (instancia == null || inscripcion == null) continue;

                        System.out.println("Pegue los CUIL (separados por coma, o uno por renglon)");
                        System.out.println("y despues presione ENTER en una linea vacia para terminar:");
                        List<String> cuils = leerListaCuils(scanner);

                        if (cuils.isEmpty()) {
                            System.out.println("No se ingreso ningun CUIL valido.");
                            continue;
                        }

                        System.out.println("Buscando archivos de " + cuils.size() + " CUIL(es)...");
                        ResultadoBusquedaMultiple resultado = consoleQueryService.porMultiplesCuiles(instancia, inscripcion, cuils);
                        files = resultado.archivos();
                        cuilsSinArchivos = resultado.cuilsSinArchivos();
                        instanciaError = instancia;
                        inscripcionError = inscripcion;
                        nombreZip = "instancia-" + instancia + "-inscripcion-" + inscripcion + "-multiples-cuiles.zip";
                        break;
                    }
                    default:
                        System.out.println("Opcion invalida.");
                        continue;
                }
            } catch (Exception e) {
                logger.error("Error al buscar los archivos", e);
                System.out.println("Ocurrio un error al buscar los archivos: " + e.getMessage());
                continue;
            }

            if (files == null || files.isEmpty()) {
                System.out.println("No se encontraron archivos para esos datos.");
            } else {
                System.out.println("Se encontraron " + files.size() + " archivo(s). Descargando...");

                Path carpeta = Paths.get(System.getProperty("user.home"), "Desktop", "ArchivosInscripcion");
                Files.createDirectories(carpeta);
                Path destino = carpeta.resolve(nombreZip);

                try (FileOutputStream fos = new FileOutputStream(destino.toFile())) {
                    amazonS3Facade.streamZipFromS3(files, fos);
                    System.out.println("Listo. Archivo guardado en: " + destino);
                } catch (Exception e) {
                    logger.error("Error al generar el ZIP", e);
                    System.out.println("Ocurrio un error al generar el archivo: " + e.getMessage());
                }
            }

            if (cuilsSinArchivos != null && !cuilsSinArchivos.isEmpty()) {
                System.out.println();
                System.out.println("No se encontraron archivos para " + cuilsSinArchivos.size() + " CUIL(es):");
                for (String cuilFaltante : cuilsSinArchivos) {
                    System.out.println("  - " + cuilFaltante);
                }
                guardarErroresJson(instanciaError, inscripcionError, cuilsSinArchivos, nombreZip);
            }

            System.out.print("Desea hacer otra descarga? (s/n): ");
            String otra = leerLinea(scanner);
            if (!otra.equalsIgnoreCase("s")) break;
        }

        System.out.println("Fin.");
        return 0;
    }

    private String leerLinea(Scanner scanner) {
        return scanner.nextLine().trim();
    }

    private Long pedirLong(Scanner scanner, String prompt) {
        System.out.print(prompt);
        String valor = leerLinea(scanner);
        try {
            return Long.parseLong(valor);
        } catch (NumberFormatException e) {
            System.out.println("Debe ingresar un numero valido.");
            return null;
        }
    }

    // Acepta CUIL separados por coma/espacio en una sola linea, o uno por
    // renglon (como queda al pegar una columna de Excel). Se sigue leyendo
    // linea por linea hasta que el usuario deja una linea vacia.
    private List<String> leerListaCuils(Scanner scanner) {
        Set<String> cuils = new LinkedHashSet<>();
        while (scanner.hasNextLine()) {
            String linea = scanner.nextLine();
            if (linea == null || linea.isBlank()) {
                break;
            }
            for (String parte : linea.split("[,;\\s]+")) {
                String cuil = parte.trim();
                if (!cuil.isEmpty()) {
                    cuils.add(cuil);
                }
            }
        }
        return new ArrayList<>(cuils);
    }

    private void guardarErroresJson(Long instanciaSedeId, Long inscripcionId, List<String> cuilsSinArchivos, String nombreZip) {
        try {
            Path carpeta = Paths.get(System.getProperty("user.home"), "Desktop", "ArchivosInscripcion");
            Files.createDirectories(carpeta);

            String base = nombreZip != null ? nombreZip.replaceFirst("\\.zip$", "") : "multiples-cuiles";
            Path destino = carpeta.resolve("errores-" + base + ".json");

            Map<String, Object> error = new LinkedHashMap<>();
            error.put("fecha", LocalDateTime.now().toString());
            error.put("instanciaSedeId", instanciaSedeId);
            error.put("inscripcionId", inscripcionId);
            error.put("cuilsSinArchivos", cuilsSinArchivos);

            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(destino.toFile(), error);
            System.out.println("Detalle de los CUIL sin archivos guardado en: " + destino);
        } catch (Exception e) {
            logger.error("Error al guardar el archivo de errores", e);
            System.out.println("No se pudo guardar el detalle de errores: " + e.getMessage());
        }
    }
}
