package com.example;

import com.example.dto.AmazonGetFileDTO;
import com.example.dto.ResultadoBusquedaMultiple;
import com.example.entity.RepositorioArchivo;
import com.example.repository.RepositorioArchivoRepository;
import com.example.service.RepositorioArchivoService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fuera de un request HTTP (por ejemplo desde el modo consola) no hay
 * contexto CDI de request ni transaccion activa, y Hibernate/Panache
 * los necesita para poder consultar. @ActivateRequestContext abre uno
 * solo durante la llamada, que es lo que recomienda Quarkus para esto.
 */
@ApplicationScoped
public class ConsoleQueryService {

    @Inject
    RepositorioArchivoRepository archivoRepository;

    @Inject
    RepositorioArchivoService archivoService;

    @ActivateRequestContext
    public List<RepositorioArchivo> porInstanciaSede(Long instanciaSedeId) {
        return archivoRepository.findRepositorioArchivoByInstanciaSedeId(instanciaSedeId);
    }

    @ActivateRequestContext
    public List<RepositorioArchivo> porInscripcion(Long inscripcionId) {
        return archivoRepository.findRepositorioArchivoByInscripcionId(inscripcionId);
    }

    @ActivateRequestContext
    public List<RepositorioArchivo> porPersona(AmazonGetFileDTO dto) {
        return archivoService.searchFile(dto);
    }

    @ActivateRequestContext
    public ResultadoBusquedaMultiple porMultiplesCuiles(Long instanciaSedeId, Long inscripcionId, List<String> cuils) {
        List<RepositorioArchivo> archivos = archivoRepository.findRepositorioArchivoByCuilsInscripcionInstancia(
                cuils, inscripcionId, instanciaSedeId);

        Set<String> cuilsConArchivos = archivos.stream()
                .map(RepositorioArchivo::getCuil)
                .collect(Collectors.toSet());

        List<String> cuilsSinArchivos = cuils.stream()
                .filter(cuil -> !cuilsConArchivos.contains(cuil))
                .collect(Collectors.toList());

        return new ResultadoBusquedaMultiple(archivos, cuilsSinArchivos);
    }
}
