package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: consulta ao {@code process} com a credencial de máquina do {@code run}
 * (ADR 0033), com prazo curto e sem efeito. Emite a versão publicada, ou
 * {@code null} quando ela não existe no workspace; a falha do {@code process}
 * chega como falha do {@code Uni}. A {@code correlationId} é a da operação que
 * pede a versão, para o {@code process} registrar a leitura com ela.
 */
public interface ProcessVersions {

  Uni<PublishedVersion> find(WorkspaceId workspace, ProcessRef version,
      String correlationId);
}
