package dev.playground.board.core.domain.model;

import dev.playground.board.core.domain.model.CardFact.CardCopied;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A cópia de cartões de um quadro: um cartão novo na coluna do original, com
 * o conteúdo dele e as etiquetas que o catálogo ainda tem; bloqueadores,
 * relações, filhos, anexos e campos de transição ficam no original.
 */
public record CardCopying(BoardLabels catalog, CodePrefix prefix,
    Authorship by) {

  public static final String COPY_MARK = " (cópia)";

  public CardCopying {
    Objects.requireNonNull(catalog, "catalog");
    Objects.requireNonNull(prefix, "prefix");
    Objects.requireNonNull(by, "by");
  }

  /**
   * A cópia de {@code original} com o id, o número, a posição e o pai dela;
   * {@code root} marca a cópia do escolhido, a única com
   * {@value #COPY_MARK} no título.
   */
  public Change<Card> copy(Card original, CardId copyId, long copyNumber,
      Position copyPosition, Optional<CardId> copyParent, boolean root) {
    String copyTitle = root ? markedAsCopy(original.title()) : original.title();
    Card copy = new Card(copyId, original.board(), original.column(),
        copyNumber, copyPosition, copyTitle, original.description(),
        original.type(), original.fields(), original.labelsIn(catalog),
        original.due(), original.checklist(), original.assignee(), copyParent,
        List.of(), List.of(), ChildCounts.none(), 0, Optional.empty(),
        Revision.unsaved(), LegacyFields.none());
    Occurrence occurrence = by.occurrence(copyId.value());
    return new Change<>(copy,
        List.of(
            new CardCreated(occurrence, original.board().value(),
                original.column().value(), copyNumber, copyTitle),
            new CardCopied(occurrence, CardRef.of(original),
                original.code(prefix))));
  }

  /**
   * WHY: o título da cópia cabe no teto do título; o original longo perde o
   * fim para caber a marca.
   */
  private static String markedAsCopy(String title) {
    int room = Card.TITLE_MAX_LENGTH - COPY_MARK.length();
    String kept = title.length() > room
        ? title.substring(0, room).strip()
        : title;
    return kept + COPY_MARK;
  }
}
