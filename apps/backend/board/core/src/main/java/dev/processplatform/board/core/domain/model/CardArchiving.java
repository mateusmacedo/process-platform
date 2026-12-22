package dev.processplatform.board.core.domain.model;

import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.CardArchived;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.CardRestored;

/**
 * O arquivo do cartão, que sai das colunas junto com a árvore dele
 * ({@link CardTree}): o arquivado guarda a coluna de onde saiu, fica fora da
 * ocupação dela e da contagem de filhos do pai, e não muda até ser
 * restaurado ({@link Card#requireLive()}).
 */
public final class CardArchiving {

  private CardArchiving() {
  }

  /**
   * Tira {@code card} das colunas junto com {@code root}, o cartão arquivado,
   * que pode ser ele mesmo.
   */
  public static Change<Card> archiveWith(Card card, Card root,
      Authorship by) {
    card.requireLive();
    requireNoRun(card);
    Card archived = card
        .withArchival(Optional.of(new Archival(by.at(), root.id())))
        .withDelegation(Optional.empty());
    return Change.of(archived,
        new CardArchived(by.occurrence(card.id().value()),
            card.column().value(), refUnlessSelf(card, root)));
  }

  /**
   * Recusa com {@code conflict} a restauração do cartão que não está
   * arquivado ou que saiu junto com outro, o único que o traz de volta.
   */
  public static void requireRestorable(Card card) {
    if (card.archival().isEmpty()) {
      throw BoardError
          .conflict(Card.THE_CARD + card.title() + " não está arquivado.");
    }
    if (!card.archival().get().isRoot(card.id())) {
      throw BoardError.conflict(Card.THE_CARD + card.title()
          + " foi arquivado junto com outro cartão: restaure aquele cartão"
          + " para trazer este de volta.");
    }
  }

  /**
   * Devolve {@code card}, arquivado, à coluna e à posição de destino, junto
   * com {@code root}, o cartão restaurado, que pode ser ele mesmo. As
   * etiquetas que o catálogo do quadro perdeu enquanto ele estava no arquivo
   * saem dele.
   */
  public static Change<Card> restoreWith(Card card, Card root,
      ColumnId targetColumn, Position targetPosition, BoardLabels catalog,
      Authorship by) {
    if (!card.isArchived()) {
      throw new IllegalStateException(
          "o cartão não está arquivado: " + card.id().value());
    }
    Card restored = card.placedAt(targetColumn, targetPosition)
        .withLabels(card.labelsIn(catalog))
        .withArchival(Optional.empty());
    return Change.of(restored,
        new CardRestored(by.occurrence(card.id().value()),
            targetColumn.value(), refUnlessSelf(card, root)));
  }

  /** O cartão arquivado ou restaurado junto, no fato; nulo quando é este. */
  private static CardRef refUnlessSelf(Card card, Card root) {
    return root.id().equals(card.id()) ? null : CardRef.of(root);
  }

  /**
   * O cartão com execução reservada não vai para o arquivo: a execução
   * ficaria presa num cartão que ninguém vê. Quem arquiva cancela antes.
   */
  private static void requireNoRun(Card card) {
    if (card.run().isPresent()) {
      throw BoardError.cardHasActiveRun(Card.THE_CARD + card.title()
          + " tem uma execução em curso: cancele-a antes de arquivar.");
    }
  }
}
