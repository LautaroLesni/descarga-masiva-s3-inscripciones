package com.example;

import com.example.entity.RepositorioArchivo;
import com.example.facade.AmazonS3Facade;
import com.example.repository.RepositorioArchivoRepository;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.jboss.logging.Logger;

import java.util.List;

@Path("/download")
public class DownloadResource {

    protected final Logger logger = Logger.getLogger(getClass());

    @Inject
    AmazonS3Facade amazonS3Facade;

    @Inject
    RepositorioArchivoRepository archivoRepository;

    @GET
    @Path("/instanciaSede/{id}")
    @Produces("application/zip")
    public Response downloadZipByInstanciaSedeId(@PathParam("id") Long id) {
        logger.info("======== downloadZipByInstanciaSedeId ========");

        List<RepositorioArchivo> files =
                archivoRepository.findRepositorioArchivoByInstanciaSedeId(id);

        if (files == null || files.isEmpty()) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("No files found for instanciaSedeId=" + id)
                    .build();
        }

        StreamingOutput stream = outputStream -> {
            logger.info("Starting ZIP stream for instanciaSedeId=" + id);
            amazonS3Facade.streamZipFromS3(files, outputStream);
        };

        return Response.ok(stream)
                .header("Content-Disposition",
                        "attachment; filename=\"instanciaSede-" + id + ".zip\"")
                .build();
    }

    @GET
    @Path("/inscripcion/{id}")
    @Produces("application/zip")
    public Response downloadZipByInscripcionId(@PathParam("id") Long id) {
        logger.info("======== downloadZipByInscripcionId ========");

        List<RepositorioArchivo> files =
                archivoRepository.findRepositorioArchivoByInscripcionId(id);

        if (files == null || files.isEmpty()) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("No files found for inscripcionId=" + id)
                    .build();
        }

        StreamingOutput stream = outputStream -> {
            logger.info("Starting ZIP stream for inscripcionId=" + id);
            amazonS3Facade.streamZipFromS3(files, outputStream);
        };

        return Response.ok(stream)
                .header("Content-Disposition",
                        "attachment; filename=\"inscripcion-" + id + ".zip\"")
                .build();
    }
}
