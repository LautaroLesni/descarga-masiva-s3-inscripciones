package com.example;

import com.example.dto.ResultadoBusquedaMultiple;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Reproduce fuera de un request HTTP (como hace el modo consola) el
 * mismo escenario que disparaba ContextNotActiveException, para
 * confirmar que @ActivateRequestContext lo resuelve.
 */
@QuarkusTest
class ConsoleQueryServiceTest {

    @Inject
    ConsoleQueryService consoleQueryService;

    @Test
    void porInstanciaSedeNoRompeSinContextoHttp() {
        assertDoesNotThrow(() -> consoleQueryService.porInstanciaSede(7741L));
    }

    @Test
    void porInscripcionNoRompeSinContextoHttp() {
        assertDoesNotThrow(() -> consoleQueryService.porInscripcion(1L));
    }

    @Test
    void porMultiplesCuilesNoRompeSinContextoHttpYReportaLosQueNoAparecen() {
        List<String> cuils = List.of("11111111", "22222222");

        ResultadoBusquedaMultiple resultado = assertDoesNotThrow(
                () -> consoleQueryService.porMultiplesCuiles(7741L, 1L, cuils));

        // CUIL inventados: ninguno deberia tener archivos.
        assertEquals(2, resultado.cuilsSinArchivos().size());
    }
}
