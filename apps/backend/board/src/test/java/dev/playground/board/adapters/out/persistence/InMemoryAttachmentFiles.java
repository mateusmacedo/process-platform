package dev.playground.board.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O fake do núcleo como bean dos testes do Quarkus, no lugar do adaptador; a
 * gravação de verdade é testada no adaptador.
 */
@Mock
@ApplicationScoped
public class InMemoryAttachmentFiles
    extends
      dev.playground.board.core.application.service.InMemoryAttachmentFiles {
}
