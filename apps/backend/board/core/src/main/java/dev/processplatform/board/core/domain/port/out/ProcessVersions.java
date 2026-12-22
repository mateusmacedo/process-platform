package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: consulta o {@code process} pela pessoa que fez o pedido, com prazo
 * (ADR 0024 e ADR 0033), e emite {@code null} quando a versão não está
 * publicada no workspace. A pessoa sem permissão de ler o processo falha com
 * {@code forbidden}, e o {@code process} que não responde, com
 * {@code process_unavailable}, sem efeito no quadro.
 */
public interface ProcessVersions {

  Uni<PublishedVersion> find(WorkspaceId workspace, ProcessVersionRef ref);
}
