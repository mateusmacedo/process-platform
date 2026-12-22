package dev.processplatform.board.core.domain.port.out;

import java.util.List;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code current} emite os vínculos em uso do quadro, cada um na versão
 * em uso, em qualquer ordem, com leitura forte; o vínculo removido não sai.
 * {@code head} emite a versão de cabeça da chave, em uso ou inativa, com
 * leitura forte, ou {@code null} quando o quadro nunca teve o vínculo.
 * {@code activate} e {@code remove} gravam numa só transação a versão nova
 * (que ainda não pode existir), a versão de cabeça do vínculo, um item de
 * outbox por fato e a chave de idempotência do contexto, e falham com
 * {@code precondition_failed} quando outra gravação do vínculo veio antes.
 */
public interface Bindings {

  Uni<List<BoardBindingVersion>> current(WorkspaceId workspace,
      BoardId board);

  /**
   * Uma versão do vínculo, a em uso ou uma antiga, como a que a reserva de um
   * cartão fixou; {@code null} quando ela não existe.
   */
  Uni<BoardBindingVersion> version(WorkspaceId workspace, BoardId board,
      BindingKey key, int version);

  Uni<BoardBindingVersion> head(WorkspaceId workspace, BoardId board,
      BindingKey key);

  Uni<BoardBindingVersion> activate(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, CommandContext context);

  Uni<BoardBindingVersion> remove(WorkspaceId workspace,
      Change<BoardBindingVersion> removal, CommandContext context);
}
