package com.example;

import com.example.dto.AmazonGetFileDTO;
import com.example.entity.RepositorioArchivo;
import com.example.facade.AmazonS3Facade;
import io.quarkus.runtime.QuarkusApplication;
import io.quarkus.runtime.annotations.QuarkusMain;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Scanner;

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
            System.out.print("Opcion (1/2/3): ");
            String opcion = leerLinea(scanner);

            List<RepositorioArchivo> files = null;
            String nombreZip = null;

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
}
