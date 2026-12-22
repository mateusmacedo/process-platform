package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.domain.model.CardFact.CardChecklistChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.ChecklistItemConverted;

/** Os itens do checklist do cartão, na ordem em que entraram. */
public final class CardChecklist {

  private CardChecklist() {
  }

  /** Acrescenta o item, ainda não feito, no fim do checklist. */
  public static Change<Card> addChecklistItem(Card card,
      ChecklistItemId itemId, String text, Authorship by) {
    return changed(card,
        card.checklist().with(new ChecklistItem(itemId, text, false)), by);
  }

  public static Change<Card> checkChecklistItem(Card card,
      ChecklistItemId itemId, Authorship by) {
    return mark(card, itemId, true, by);
  }

  public static Change<Card> uncheckChecklistItem(Card card,
      ChecklistItemId itemId, Authorship by) {
    return mark(card, itemId, false, by);
  }

  public static Change<Card> removeChecklistItem(Card card,
      ChecklistItemId itemId, Authorship by) {
    card.checklist().require(itemId);
    return changed(card, card.checklist().without(itemId), by);
  }

  /**
   * O item sai do checklist e vira o cartão filho {@code child}; o filho nasce
   * à parte, com o texto do item como título.
   */
  public static Change<Card> convertChecklistItem(Card card,
      ChecklistItemId itemId, CardId child, Authorship by) {
    ChecklistItem item = card.checklist().require(itemId);
    return Change.of(card.withChecklist(card.checklist().without(itemId)),
        new ChecklistItemConverted(by.occurrence(card.id().value()),
            itemId.value(), item.text(),
            new CardRef(child.value(), item.text())));
  }

  private static Change<Card> mark(Card card, ChecklistItemId itemId,
      boolean done, Authorship by) {
    ChecklistItem item = card.checklist().require(itemId);
    if (item.done() == done) {
      return Change.none(card);
    }
    return changed(card, card.checklist()
        .replaced(new ChecklistItem(itemId, item.text(), done)), by);
  }

  private static Change<Card> changed(Card card, Checklist checklist,
      Authorship by) {
    return Change.of(card.withChecklist(checklist),
        new CardChecklistChanged(by.occurrence(card.id().value()),
            checklist.done(), checklist.total()));
  }
}
