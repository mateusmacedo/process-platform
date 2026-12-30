package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Guarda as sugestões, cada uma no workspace dela. */
public interface Suggestions {

  /** A sugestão, ou um item nulo quando ela não existe no espaço. */
  Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id);

  /** Grava a sugestão nova; {@code false} quando o id já existe. */
  Uni<Boolean> create(Suggestion suggestion);

  /**
   * Grava a tentativa que vai começar, com a posse dela. {@code false} quando a
   * sugestão não aguarda mais ou a contagem gravada não é a anterior a esta, o
   * que diz que outra execução a tomou primeiro.
   *
   * <p>
   * WHY: a tentativa conta antes da chamada ao modelo, e não depois, para uma
   * queda no meio não virar repetição paga sem limite.
   */
  Uni<Boolean> claim(Suggestion attempted);

  /**
   * Grava o desfecho e apaga o material; {@code false} quando a sugestão já
   * tinha um.
   */
  Uni<Boolean> conclude(Suggestion concluded);

  /**
   * O desfecho de quem responde: como {@link #conclude}, e {@code false} também
   * quando outra execução já tomou a sugestão para si.
   */
  Uni<Boolean> concludeAttempt(Suggestion concluded);

  /**
   * Apaga as partes gravadas de uma sugestão encerrada. A falha não é devolvida:
   * a validade da tabela apaga o que ficar.
   */
  Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id);
}
