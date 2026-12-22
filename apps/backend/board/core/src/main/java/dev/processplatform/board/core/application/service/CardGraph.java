package dev.processplatform.board.core.application.service;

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

  private CardGraph() {
  }

  /** Se {@code candidate} descende de {@code ancestor}, pela cadeia de pais. */
  static Uni<Boolean> descendsFrom(Cards cards, WorkspaceId workspace,
      Card candidate, CardId ancestor) {
    return climb(cards, workspace, candidate, ancestor, new HashSet<>());
  }

  /**
   * Se {@code target} bloqueia {@code from}, direto ou por uma cadeia de
   * bloqueadores.
   */
  static Uni<Boolean> dependsOn(Cards cards, WorkspaceId workspace, Card from,
      CardId target) {
    Set<CardId> visited = new HashSet<>();
    visited.add(from.id());
    return search(cards, workspace, from.blockers(), target, visited);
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
      Card current, CardId ancestor, Set<CardId> visited) {
    if (current.parent().isEmpty() || !visited.add(current.id())) {
      return Uni.createFrom().item(false);
    }
    CardId parentId = current.parent().get();
    if (parentId.equals(ancestor)) {
      return Uni.createFrom().item(true);
    }
    return cards.find(workspace, parentId)
        .flatMap(parent -> parent == null
            ? Uni.createFrom().item(false)
            : climb(cards, workspace, parent, ancestor, visited));
  }

  private static Uni<Boolean> search(Cards cards, WorkspaceId workspace,
      List<CardId> level, CardId target, Set<CardId> visited) {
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
      return search(cards, workspace, deeper, target, visited);
    });
  }
}
