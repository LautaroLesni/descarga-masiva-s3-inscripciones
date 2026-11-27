package com.example;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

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
}
