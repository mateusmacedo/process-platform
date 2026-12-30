package dev.processplatform.assistance.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A sugestão enquanto é respondida: as partes, a posse e o que pediram dela.
 *
 * <p>
 * INVARIANT: toda escrita é condicionada a a sugestão aguardar na mesma
 * tentativa de {@code attempted}.
 */
public interface SuggestionProgress {

  /** As partes gravadas, na ordem de {@code seq}. */
  Uni<List<SuggestionPart>> parts(WorkspaceId workspace, SuggestionId id);

  /**
   * Grava a parte e renova a posse na mesma transação; {@code false} quando a
   * tentativa não é mais a dona ou o {@code seq} já existe.
   */
  Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd);

  /** Renova a posse; {@code false} quando a tentativa não é mais a dona. */
  Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd);

  /**
   * Grava a etapa em que a tentativa entrou e anuncia a mudança; {@code false}
   * quando ela já era essa, quando a tentativa não é mais a dona ou quando a
   * gravação falhou.
   *
   * <p>
   * WHY: a etapa é informativa, e por isso a falha dela não derruba a resposta.
   *
   * @param tool
   *          a ferramenta consultada, ou nulo fora de uma consulta
   */
  Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage, String tool);

  Uni<SuggestionControl> control(WorkspaceId workspace, SuggestionId id);
}
