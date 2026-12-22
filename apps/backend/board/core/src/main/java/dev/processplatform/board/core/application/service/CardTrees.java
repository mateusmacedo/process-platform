package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTree;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Lê o cartão com os descendentes que um comando leva junto, nível por
 * nível, pelo índice dos filhos de cada cartão e pela leitura forte de cada
 * filho. Entram só os que o comando leva: os cartões das colunas, para
 * arquivar e copiar, e os que saíram com a raiz, para restaurar.
 *
 * <p>
 * NOTE: a contagem de filhos de cada cartão diz quantos vêm do nível seguinte
 * antes de lê-los (no cartão das colunas, os filhos nas colunas; no
 * arquivado, os que saíram com ele), e a leitura recusa antes de passar do
 * teto do comando ({@link CardTree.Reach}). O cartão sem filhos contados não
 * tem índice a ler.
 */
final class CardTrees {

  private static final int CONCURRENCY = 4;

  /** O que a leitura de uma árvore acumula, nível a nível. */
  private record Reading(WorkspaceId workspace, Card root, CardTree.Reach reach,
      Predicate<Card> belongs, Map<CardId, List<Card>> childrenOf,
      Set<CardId> seen) {
  }

  private CardTrees() {
  }

  /** O cartão das colunas com os descendentes que também estão nelas. */
  static Uni<CardTree> live(Cards cards, WorkspaceId workspace, Card root,
      BoardColumns columns, CardTree.Reach reach) {
    return read(cards, columns, new Reading(workspace, root, reach,
        card -> !card.isArchived(), new HashMap<>(), new HashSet<>()));
  }

  /** O cartão arquivado com os descendentes que saíram com ele. */
  static Uni<CardTree> archivedWith(Cards cards, WorkspaceId workspace,
      Card root, BoardColumns columns) {
    Predicate<Card> sameArchive = card -> card.archival()
        .filter(archival -> archival.isRoot(root.id())).isPresent();
    return read(cards, columns, new Reading(workspace, root,
        CardTree.Reach.RESTORE, sameArchive, new HashMap<>(), new HashSet<>()));
  }

  private static Uni<CardTree> read(Cards cards, BoardColumns columns,
      Reading reading) {
    reading.seen().add(reading.root().id());
    return level(cards, reading, List.of(reading.root()), 1)
        .map(done -> CardTree.of(reading.root(), reading.childrenOf(),
            columns));
  }

  private static Uni<Boolean> level(Cards cards, Reading reading,
      List<Card> parents, int count) {
    reading.reach().requireWithin(reading.root(), count);
    List<Card> counted = new ArrayList<>();
    int expected = count;
    for (Card parent : parents) {
      if (parent.children().total() > 0) {
        counted.add(parent);
        expected += parent.children().total();
      }
    }
    if (counted.isEmpty()) {
      return Uni.createFrom().item(true);
    }
    reading.reach().requireWithin(reading.root(), expected);
    List<Uni<List<CardId>>> reads = new ArrayList<>();
    for (Card parent : counted) {
      reads.add(cards.children(reading.workspace(), parent.id()));
    }
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .flatMap(indexed -> children(cards, reading, counted, indexed))
        .flatMap(next -> level(cards, reading, next, count + next.size()));
  }

  private static Uni<List<Card>> children(Cards cards, Reading reading,
      List<Card> parents, List<List<CardId>> indexed) {
    List<CardId> unseen = new ArrayList<>();
    for (List<CardId> ids : indexed) {
      for (CardId id : ids) {
        if (reading.seen().add(id)) {
          unseen.add(id);
        }
      }
    }
    if (unseen.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    Set<CardId> parentIds = new HashSet<>();
    for (Card parent : parents) {
      parentIds.add(parent.id());
    }
    return CardGraph.existing(cards, reading.workspace(), unseen)
        .map(found -> taken(reading, parentIds, found));
  }

  /**
   * Os filhos lidos que o comando leva, cada um junto do pai; o que o índice
   * ainda lista sob outro pai fica de fora.
   */
  private static List<Card> taken(Reading reading, Set<CardId> parentIds,
      List<Card> found) {
    List<Card> taken = new ArrayList<>();
    for (Card child : found) {
      boolean underLevel = child.parent().isPresent()
          && parentIds.contains(child.parent().get());
      if (underLevel && reading.belongs().test(child)) {
        reading.childrenOf()
            .computeIfAbsent(child.parent().get(), key -> new ArrayList<>())
            .add(child);
        taken.add(child);
      }
    }
    return taken;
  }
}
