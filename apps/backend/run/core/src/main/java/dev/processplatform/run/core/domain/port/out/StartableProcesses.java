package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A versão publicada que um evento inicia, com o desenho, lida no
 * {@code process} com a credencial de máquina do {@code run} (ADR 0033), como a
 * porta {@link ProcessVersions}. Vazia quando ela não existe no workspace.
 */
public interface StartableProcesses {

  Uni<Optional<StartableProcess>> find(WorkspaceId workspace,
      ProcessRef version, String correlationId);
}
