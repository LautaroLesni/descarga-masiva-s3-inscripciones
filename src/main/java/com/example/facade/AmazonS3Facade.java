package com.example.facade;

import com.amazonaws.services.s3.model.AmazonS3Exception;
import com.amazonaws.services.s3.model.S3Object;
import com.example.dto.AmazonGetFileDTO;
import com.example.dto.FileResponseDTO;
import com.example.dto.RepositorioArchivoDTO;
import com.example.entity.RepositorioArchivo;
import com.example.service.AmazonS3Service;
import com.example.service.RepositorioArchivoService;
import com.example.service.integration.AmazonClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@ApplicationScoped
public class AmazonS3Facade {

    protected final Logger logger = Logger.getLogger(getClass());

    @Inject
    RepositorioArchivoService repositorioArchivoService;

    @Inject
    AmazonS3Service amazonS3Service;

    @Inject
    AmazonClient amazonClient;




    public List<RepositorioArchivoDTO> getFromAmazonS3(AmazonGetFileDTO amazonFileInfo) {
         return buildRepositorioArchivo(repositorioArchivoService.searchFile(amazonFileInfo));
    }
    public List<RepositorioArchivoDTO> buildRepositorioArchivo(List<RepositorioArchivo> fileResponse){
        List<RepositorioArchivoDTO> repositorioArchivoDTOList = new ArrayList<>();
        for (RepositorioArchivo repositorioArchivo : fileResponse) {
            repositorioArchivoDTOList.add(RepositorioArchivoDTO.builder()
                    .id(repositorioArchivo.getId())
                    .nombre(repositorioArchivo.getNombre())
                    .cuil(repositorioArchivo.getCuil())
                    .descripcion(repositorioArchivo.getDescripcion())
                    .metadata(repositorioArchivo.getMetadata())
                    .inscripcion(repositorioArchivo.getInscripcionId())
                    .instancia(repositorioArchivo.getInstanciaSedeId())
                    .estado(repositorioArchivo.getEstado()).build());
        }
        return repositorioArchivoDTOList;
    }

    public FileResponseDTO build(String fileName, String base64){
        FileResponseDTO fileResponse = new FileResponseDTO();
        fileResponse.setBase64(base64);
        fileResponse.setFileName(fileName);
        return fileResponse;
    }

    public FileResponseDTO downloadFile(String fileName) throws IOException{
        if(!fileName.equals("")){
            Path response = amazonS3Service.getFileResource(fileName);
            String base64 = amazonClient.convertResourceToBase64(response);
            FileResponseDTO fileResponseDTO = build(fileName, base64);
            return fileResponseDTO;
        } else {
            return null;
        }
    }

    public byte[] downloadAndZipFilesFromS3(List<RepositorioArchivo> files) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {

            for (RepositorioArchivo file : files) {
                try {
                    // Check if the S3 object exists
                    if (!amazonClient.doesObjectExist(file.getNombre())) {
                        logger.warn("Skipping missing S3 key: " + file.getNombre());
                        continue; // skip this file
                    }

                    // Stream the file directly from S3 into the ZIP
                    try (S3Object s3Object = amazonClient.getS3Object(file.getNombre());
                         InputStream s3InputStream = s3Object.getObjectContent()) {

                        ZipEntry entry = new ZipEntry(file.getCuil()+"_"+file.getMetadata());
                        zos.putNextEntry(entry);

                        // Transfer the contents directly to the ZIP
                        s3InputStream.transferTo(zos);
                        zos.closeEntry();
                    }

                } catch (AmazonS3Exception e) {
                    if ("NoSuchKey".equals(e.getErrorCode())) {
                        logger.warn("Skipping missing S3 key (caught exception): " + file.getNombre());
                    } else {
                        logger.error("Failed to download S3 file: " + file.getNombre(), e);
                    }
                } catch (IOException e) {
                    logger.error("Failed to add file to ZIP: " + file.getNombre(), e);
                }
            }

            zos.finish();
            return baos.toByteArray();

        } catch (IOException e) {
            logger.error("Error creating ZIP archive.", e);
            throw new RuntimeException("Failed to create ZIP file.", e);
        }
    }

    public void streamZipFromS3(
            List<RepositorioArchivo> files,
            OutputStream outputStream) {

        Set<String> nombresUsados = new HashSet<>();
        int total = files.size();
        int cadaCuanto = Math.max(1, total / 50);
        int procesados = 0;

        try (ZipOutputStream zipOut = new ZipOutputStream(outputStream)) {

            for (RepositorioArchivo file : files) {
                try {
                    // Bajar directo con GET en vez de chequear antes con HEAD
                    // (doesObjectExist): algunos gateways/WAF delante del S3
                    // bloquean HEAD con 403 aunque GET funcione bien.
                    try (S3Object s3Object = amazonClient.getS3Object(file.getNombre());
                         InputStream s3Stream = s3Object.getObjectContent()) {

                        String carpeta = (file.getCuil() != null && !file.getCuil().isBlank())
                                ? file.getCuil()
                                : "sin_cuil";

                        String nombreEntrada = nombreEntradaDisponible(carpeta, file.getMetadata(), nombresUsados);

                        ZipEntry entry = new ZipEntry(nombreEntrada);

                        zipOut.putNextEntry(entry);

                        // STREAM directly into ZIP
                        s3Stream.transferTo(zipOut);

                        zipOut.closeEntry();
                    }

                } catch (AmazonS3Exception e) {
                    if ("NoSuchKey".equals(e.getErrorCode())) {
                        logger.warn("Skipping missing S3 key: " + file.getNombre());
                    } else {
                        logger.error("Failed to add file to ZIP: " + file.getNombre(), e);
                    }
                } catch (Exception e) {
                    logger.error("Failed to add file to ZIP: " + file.getNombre(), e);
                }

                procesados++;
                if (procesados % cadaCuanto == 0 || procesados == total) {
                    System.out.print("\rDescargando... " + procesados + "/" + total + " archivos");
                    System.out.flush();
                }
            }
            System.out.println();

            zipOut.finish();

        } catch (IOException e) {
            throw new RuntimeException("Error while streaming ZIP from S3", e);
        }
    }

    // Si "carpeta/nombre" ya esta usado, prueba "carpeta/nombre (1)",
    // "carpeta/nombre (2)", etc. (igual que al descargar un archivo
    // repetido desde el navegador) hasta encontrar uno libre.
    private String nombreEntradaDisponible(String carpeta, String nombreArchivo, Set<String> nombresUsados) {
        String candidato = carpeta + "/" + nombreArchivo;
        if (nombresUsados.add(candidato)) {
            return candidato;
        }

        String base = nombreArchivo;
        String extension = "";
        int puntoFinal = nombreArchivo.lastIndexOf('.');
        if (puntoFinal > 0) {
            base = nombreArchivo.substring(0, puntoFinal);
            extension = nombreArchivo.substring(puntoFinal);
        }

        int contador = 1;
        String candidatoNumerado;
        do {
            candidatoNumerado = carpeta + "/" + base + " (" + contador + ")" + extension;
            contador++;
        } while (!nombresUsados.add(candidatoNumerado));

        return candidatoNumerado;
    }

}
