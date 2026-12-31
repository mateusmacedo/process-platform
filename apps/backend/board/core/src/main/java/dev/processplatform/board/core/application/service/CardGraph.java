package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.BoardError;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Os caminhos entre cartões que o comando lê antes de ligar dois deles: a
 * cadeia de pais e a de bloqueadores. Cada cartão é lido uma vez, e o caminho
 * para num cartão que não existe mais ou que já foi visto, então um ciclo
 * gravado antes não prende a leitura.
 */
final class CardGraph {

  // WHY: os bloqueadores de um nível e as pontas das relações são lidos
  // juntos, com o mesmo limite das leituras em paralelo do access, para um
  // cartão com muitos deles não abrir uma leitura por cartão de uma vez.
  static final int CONCURRENCY = 4;

  // WHY: a transação do DynamoDB tem teto de 100 ações, e a gravação confere
  // cada cartão lido no caminho junto do que grava, do recibo e dos fatos.
  static final int PATH_MAX = 80;

  private CardGraph() {
  }

  /** Recusa o caminho longo demais para a gravação conferir por inteiro. */
  static List<Card> requireCheckable(List<Card> read) {
    if (read.size() > PATH_MAX) {
      throw BoardError.conflict("A cadeia de cartões passa de " + PATH_MAX
          + " e não pode ser conferida contra ciclo.");
    }
    return read;
  }

  /** Se {@code candidate} descende de {@code ancestor}, pela cadeia de pais. */
  static Uni<Boolean> descendsFrom(Cards cards, WorkspaceId workspace,
      Card candidate, CardId ancestor, List<Card> read) {
    read.add(candidate);
    return climb(cards, workspace, candidate, ancestor, new HashSet<>(), read);
  }

  /**
   * Se {@code target} bloqueia {@code from}, direto ou por uma cadeia de
   * bloqueadores.
   */
  static Uni<Boolean> dependsOn(Cards cards, WorkspaceId workspace, Card from,
      CardId target, List<Card> read) {
    Set<CardId> visited = new HashSet<>();
    visited.add(from.id());
    read.add(from);
    return search(cards, workspace, from.blockers(), target, visited, read);
  }

  /**
   * Os cartões que ainda existem entre os ids, na ordem dos ids.
   *
   * <p>
   * NOTE: {@code ids} nunca vem vazio: quem chama só lê quando há o que ler.
   */
  static Uni<List<Card>> existing(Cards cards, WorkspaceId workspace,
      List<CardId> ids) {
    List<Uni<Optional<Card>>> reads = new ArrayList<>();
    for (CardId id : ids) {
      reads.add(cards.find(workspace, id).map(Optional::ofNullable));
    }
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY)
        .andFailFast()
        .map(found -> found.stream().flatMap(Optional::stream).toList());
  }

  private static Uni<Boolean> climb(Cards cards, WorkspaceId workspace,
      Card current, CardId ancestor, Set<CardId> visited, List<Card> read) {
    if (current.parent().isEmpty() || !visited.add(current.id())) {
      return Uni.createFrom().item(false);
    }
    CardId parentId = current.parent().get();
    if (parentId.equals(ancestor)) {
      return Uni.createFrom().item(true);
    }
    return cards.find(workspace, parentId).flatMap(parent -> {
      if (parent == null) {
        return Uni.createFrom().item(false);
      }
      read.add(parent);
      return climb(cards, workspace, parent, ancestor, visited, read);
    });
  }

  private static Uni<Boolean> search(Cards cards, WorkspaceId workspace,
      List<CardId> level, CardId target, Set<CardId> visited,
      List<Card> read) {
    List<CardId> unseen = new ArrayList<>();
    for (CardId id : level) {
      if (id.equals(target)) {
        return Uni.createFrom().item(true);
      }
      if (visited.add(id)) {
        unseen.add(id);
      }
    }
    if (unseen.isEmpty()) {
      return Uni.createFrom().item(false);
    }
    return existing(cards, workspace, unseen).flatMap(found -> {
      List<CardId> deeper = new ArrayList<>();
      for (Card card : found) {
        deeper.addAll(card.blockers());
      }
      read.addAll(found);
      return search(cards, workspace, deeper, target, visited, read);
    });
  }
}
