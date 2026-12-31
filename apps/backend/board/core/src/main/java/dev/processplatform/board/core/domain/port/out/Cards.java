package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o cartão não existe no
 * workspace. As escritas recebem os fatos e o contexto do comando e gravam na
 * mesma transação um item de outbox e um item de histórico do cartão por fato
 * e a chave de idempotência do contexto (ADR 0032 e ADR 0037); a mudança nunca
 * chega vazia. {@code save} emite o cartão com a revisão nova e falha com o
 * erro de domínio {@code precondition_failed} quando a revisão lida já não é a
 * gravada. {@code create} grava junto, ou não grava nada, o cartão novo, o
 * quadro com o número seguinte e mais um cartão na contagem, e a coluna como o
 * cartão a deixou; falha com {@code precondition_failed} quando o quadro já
 * deu o número do cartão a outro ou a coluna mudou desde a leitura.
 * {@code list}
 * emite os cartões da coluna em ordem de posição, com desempate pelo id, até
 * {@code limit} por página, só os que a busca aceita; pode emitir menos que
 * {@code limit} com um cursor, quando para de ler antes de completar a página.
 * O cursor da página seguinte é {@code null} na última, e um cursor que ela não
 * emitiu é entrada inválida. {@code preceding} e {@code following} emitem até
 * {@code limit} cartões da coluna de {@code anchor}, antes e depois dele, do
 * mais próximo ao mais distante; leem do índice da coluna, que pode estar um
 * instante atrás da última escrita. {@code move} grava junto, ou não grava
 * nada, o cartão, as colunas e os vizinhos do movimento, cada um com a condição
 * da revisão lida, e emite o cartão com a revisão nova; falha com
 * {@code precondition_failed} quando algum deles mudou desde a leitura.
 * {@code retype} grava junto, ou não grava nada, o cartão, com a condição da
 * revisão lida, e, quando o tipo muda, mais um cartão na contagem do tipo
 * novo, que precisa existir, e menos um na do anterior; emite o cartão com a
 * revisão nova e falha com {@code precondition_failed} quando o cartão mudou
 * ou o tipo novo saiu do quadro desde a leitura. A criação de um filho grava
 * junto o pai, com a contagem dos filhos e os fatos dele, quando houver, e com
 * a condição da revisão lida; o movimento grava junto o pai do cartão que
 * muda de coluna, com a contagem, e confere a revisão dos cartões de
 * {@code guards}, sem gravá-los. {@code reparent} grava junto, ou não grava
 * nada, o cartão e os pais de antes e de depois, com a contagem, cada um com
 * a condição da revisão lida, e emite o cartão com a revisão nova; falha com
 * {@code precondition_failed} quando algum deles mudou desde a leitura.
 * Toda gravação que liga um filho a um pai (criação sob o pai, conversão,
 * troca do pai e cópia) grava junto o índice dos filhos do pai, que
 * {@code children} lê com leitura forte, com os filhos nas colunas e os
 * arquivados. {@code shift} grava junto, ou não grava nada, os cartões
 * arquivados ou restaurados, as colunas e o pai da raiz, cada um com a
 * condição da revisão lida, e tira a raiz do índice do pai solto; emite a
 * raiz com a revisão nova. {@code copy} grava junto, ou não grava nada, as
 * cópias, que ainda não podem existir, o quadro com os números delas (na
 * condição de que o gravado ainda tenha o primeiro) e a contagem, as colunas
 * e o pai, com a condição da revisão lida, e a contagem dos tipos das
 * cópias; emite a cópia da raiz. As duas falham com
 * {@code precondition_failed} quando algum deles mudou desde a leitura.
 * {@code archived} emite os cartões arquivados do quadro (só as raízes), do
 * mais recente ao mais antigo, como {@code list}, pelo índice do arquivo.
 * {@code relate} grava junto, ou não grava nada, as duas pontas da relação,
 * cada uma inteira, com os fatos dela e a condição da revisão lida, e emite
 * o cartão do pedido com a revisão nova; falha com
 * {@code precondition_failed} quando alguma das pontas mudou desde a leitura.
 */
public interface Cards extends WriteDisputes {

  Uni<Card> find(WorkspaceId workspace, CardId id);

  Uni<Card> create(NewCard creation, CommandContext context);

  Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context);

  Uni<List<Card>> preceding(WorkspaceId workspace, Card anchor, int limit);

  Uni<List<Card>> following(WorkspaceId workspace, Card anchor, int limit);

  Uni<Card> move(WorkspaceId workspace, CardMove move, CommandContext context);

  Uni<Card> retype(WorkspaceId workspace, Change<Card> change,
      Optional<CardTypeId> previous, CommandContext context);

  /**
   * Grava o bloqueio sobre a revisão lida, só enquanto cada cartão do caminho
   * de bloqueadores conferido contra ciclo segue na revisão lida.
   */
  Uni<Card> block(WorkspaceId workspace, Change<Card> change, List<Card> path,
      CommandContext context);

  /**
   * NOTE: {@code previous} é o pai que o cartão tinha antes da mudança, que
   * deixa de listá-lo entre os filhos.
   */
  Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      Optional<CardId> previous, List<Card> parents,
      List<Card> path, CommandContext context);

  Uni<List<CardId>> children(WorkspaceId workspace, CardId parent);

  Uni<Card> shift(WorkspaceId workspace, CardTreeShift shift,
      CommandContext context);

  Uni<Card> copy(WorkspaceId workspace, CardTreeCopy copy,
      CommandContext context);

  Uni<Results> archived(WorkspaceId workspace, ArchiveListing listing);

  Uni<Card> relate(WorkspaceId workspace, RelationChange change,
      CommandContext context);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /**
   * O cartão que o índice da tarefa aponta como o filho que a executa;
   * {@code null} quando a tarefa nunca foi delegada. O filho pode já ter
   * saído do quadro: quem lê confere o elo no próprio cartão.
   */
  Uni<CardId> delegatedTo(WorkspaceId workspace, TaskId task);

  /**
   * NOTE: {@code board} já tem o número seguinte, e {@code column}, a ocupação e
   * o fim com o cartão; o número do cartão é o que o quadro gravado precisa ter.
   * {@code parent} é o pai do cartão que nasce filho, já com ele na contagem
   * dos filhos e, quando a criação também muda o pai, com os fatos dele.
   */
  record NewCard(Board board, Column column, Change<Card> card,
      Optional<Change<Card>> parent, Optional<DelegationClaim> claim) {
    public NewCard {
      requireBoard(board);
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(parent, "parent");
      Objects.requireNonNull(claim, "claim");
    }

    public NewCard(Board board, Column column, Change<Card> card,
        Optional<Change<Card>> parent) {
      this(board, column, card, parent, Optional.empty());
    }

    public NewCard(Board board, Column column, Change<Card> card) {
      this(board, column, card, Optional.empty());
    }
  }

  /**
   * O índice da tarefa delegada, gravado com o cartão filho que nasce para
   * executá-la: com a condição de não existir ou de ainda apontar para o
   * filho lido antes ({@code released}), que já não segura a tarefa.
   */
  record DelegationClaim(TaskId task, Optional<CardId> released) {
    public DelegationClaim {
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(released, "released");
    }
  }

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(BoardId board, ColumnId column, CardSearch search,
      String cursor, int limit) {
    public Listing {
      requireBoard(board);
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(search, "search");
    }
  }

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record ArchiveListing(BoardId board, String cursor, int limit) {
    public ArchiveListing {
      requireBoard(board);
    }
  }

  record Results(List<Card> cards, String nextCursor) {
    public Results {
      cards = List.copyOf(cards);
    }
  }

  private static void requireBoard(Object board) {
    Objects.requireNonNull(board, "board");
  }
}
