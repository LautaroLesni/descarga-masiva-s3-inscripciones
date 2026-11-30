package com.example.dto;

import com.example.entity.RepositorioArchivo;

import java.util.List;

public record ResultadoBusquedaMultiple(
        List<RepositorioArchivo> archivos,
        List<String> cuilsSinArchivos
) {
}
