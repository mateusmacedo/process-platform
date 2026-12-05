package dev.playground.board.core.domain.port.out;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * NOTE: {@code find} emite {@code null} quando o quadro não existe no
 * workspace. {@code create} e {@code save} emitem o quadro com a revisão nova
 * e reservam o nome dele no workspace ({@link Board#nameKey()}), falhando com
 * o erro de domínio {@code conflict} quando outro quadro já tem o nome;
 * {@code save} grava {@code changed} sobre {@code read}, a versão lida, e
 * falha com {@code precondition_failed} quando ela já não é a gravada.
 * {@code delete} apaga o quadro com tudo o que fica na partição dele e libera
 * o nome, e falha com {@code precondition_failed} quando o quadro mudou desde
 * a leitura. {@code list} emite os quadros do workspace pelo nome comparável,
 * com desempate pelo id, até {@code limit} por página; o cursor da página
 * seguinte é {@code null} na última, e um cursor que ela não emitiu é entrada
 * inválida.
 */
public interface Boards {

  Uni<Board> find(WorkspaceId workspace, BoardId id);

  Uni<Board> create(Board board);

  Uni<Board> save(Board read, Board changed);

  Uni<Void> delete(Board board);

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
