package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.Revision;
import java.util.List;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventStartClaim;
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
 * As reservas do vínculo por evento ({@code claims}) entram na mesma
 * transação: a nova só é gravada livre ou já do próprio vínculo, com a mesma
 * falha quando outro vínculo a segura.
 */
public interface Bindings {

  Uni<List<BoardBindingVersion>> current(WorkspaceId workspace,
      BoardId board);

  /**
   * Uma versão do vínculo, a em uso ou uma antiga, como a que a reserva de um
   * cartão fixou; {@code null} quando ela não existe.
   */
  /**
   * Quantas ativações o quadro já gravou. Quem apaga uma coluna lê antes dos
   * vínculos, e a remoção só vale enquanto o número for o mesmo.
   */
  Uni<Revision> generation(WorkspaceId workspace, BoardId board);

  Uni<BoardBindingVersion> version(WorkspaceId workspace, BoardId board,
      BindingKey key, int version);

  Uni<BoardBindingVersion> head(WorkspaceId workspace, BoardId board,
      BindingKey key);

  /**
   * As reservas do workspace que têm dono entre as pedidas, com leitura
   * forte; a que está livre não sai.
   */
  Uni<List<EventStartClaim>> owners(WorkspaceId workspace,
      List<EventStartClaim> wanted);

  Uni<BoardBindingVersion> activate(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, EventStartClaim.Changes claims,
      CommandContext context);

  Uni<BoardBindingVersion> remove(WorkspaceId workspace,
      Change<BoardBindingVersion> removal, EventStartClaim.Changes claims,
      CommandContext context);
}
