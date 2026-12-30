package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Chama quem responde as sugestões. A mensagem leva só o identificador: nem o
 * texto da pessoa nem o token dela saem do serviço por aqui.
 */
public interface SuggestionQueue {

  Uni<Void> send(WorkspaceId workspace, SuggestionId id);
}
