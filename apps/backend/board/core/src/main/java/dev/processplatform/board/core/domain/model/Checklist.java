package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.board.core.BoardError;

/**
 * O checklist do cartão, na ordem em que os itens entraram.
 *
 * <p>
 * NOTE: o checklist mora no item do cartão; o teto de {@value #MAX_ITEMS}
 * itens o deixa longe dos 400 KB do DynamoDB.
 */
public record Checklist(List<ChecklistItem> items) {

  public static final int MAX_ITEMS = 100;

  public Checklist {
    items = List.copyOf(items);
  }

  public static Checklist none() {
    return new Checklist(List.of());
  }

  public boolean isEmpty() {
    return items.isEmpty();
  }

  /** Quantos itens estão feitos. */
  public int done() {
    int done = 0;
    for (ChecklistItem item : items) {
      if (item.done()) {
        done++;
      }
    }
    return done;
  }

  public int total() {
    return items.size();
  }

  public ChecklistItem require(ChecklistItemId id) {
    for (ChecklistItem item : items) {
      if (item.id().equals(id)) {
        return item;
      }
    }
    throw BoardError.notFound("Item do checklist não encontrado");
  }

  /** O checklist com o item novo no fim. */
  Checklist with(ChecklistItem item) {
    if (items.size() >= MAX_ITEMS) {
      throw BoardError.conflict(
          "O checklist tem no máximo " + MAX_ITEMS + " itens.");
    }
    List<ChecklistItem> grown = new ArrayList<>(items);
    grown.add(item);
    return new Checklist(grown);
  }

  /** O checklist com o item trocado no mesmo lugar. */
  Checklist replaced(ChecklistItem item) {
    List<ChecklistItem> changed = new ArrayList<>();
    for (ChecklistItem current : items) {
      changed.add(current.id().equals(item.id()) ? item : current);
    }
    return new Checklist(changed);
  }

  Checklist without(ChecklistItemId id) {
    List<ChecklistItem> kept = new ArrayList<>();
    for (ChecklistItem current : items) {
      if (!current.id().equals(id)) {
        kept.add(current);
      }
    }
    return new Checklist(kept);
  }
}
