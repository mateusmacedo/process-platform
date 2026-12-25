package dev.processplatform.board.core.domain.port.out;

import java.util.List;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o quadro não existe no
 * workspace. As escritas recebem a mudança com os fatos e o contexto do
 * comando, e gravam numa só transação o quadro, um item de outbox por fato e
 * a chave de idempotência do contexto (ADR 0032 e ADR 0037); a mudança nunca
 * chega vazia. {@code create} e {@code save} emitem o quadro com a revisão
 * nova e reservam o nome dele no workspace ({@link Board#nameKey()}), falhando
 * com o erro de domínio {@code conflict} quando outro quadro já tem o nome;
 * {@code save} grava o estado da mudança sobre {@code read}, a versão lida, e
 * falha com {@code precondition_failed} quando ela já não é a gravada.
 * {@code delete} apaga o quadro da mudança com tudo o que fica na partição
 * dele e libera o nome, e falha com {@code precondition_failed} quando o
 * quadro mudou desde a leitura. {@code list} emite os quadros do workspace
 * pelo nome comparável, com desempate pelo id, até {@code limit} por página;
 * o cursor da página seguinte é {@code null} na última, e um cursor que ela
 * não emitiu é entrada inválida.
 */
public interface Boards extends WriteDisputes {

  Uni<Board> find(WorkspaceId workspace, BoardId id);

  Uni<Board> create(Change<Board> creation, CommandContext context);

  Uni<Board> save(Board read, Change<Board> change, CommandContext context);

  Uni<Void> delete(Change<Board> deletion, CommandContext context);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(String cursor, int limit) {
  }

  record Results(List<Board> boards, String nextCursor) {

    public Results {
      boards = List.copyOf(boards);
    }
  }
}
