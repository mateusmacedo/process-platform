package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;

/**
 * O checklist do cartão, gravado como texto JSON no item dele.
 *
 * <p>
 * WHY: o JSON guarda a ordem dos itens, que é a da tela, como os valores dos
 * campos ({@link FieldsJson}).
 */
final class ChecklistJson {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<List<Entry>> ENTRIES = new TypeReference<>() {
  };

  record Entry(String id, String text, boolean done) {
  }

  private ChecklistJson() {
  }

  static String write(Checklist checklist) {
    List<Entry> entries = new ArrayList<>();
    for (ChecklistItem item : checklist.items()) {
      entries.add(new Entry(item.id().value(), item.text(), item.done()));
    }
    try {
      return JSON.writeValueAsString(entries);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("checklist sem forma de JSON",
          unexpected);
    }
  }

  static Checklist read(String json) {
    List<Entry> entries;
    try {
      entries = JSON.readValue(json, ENTRIES);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("checklist gravado fora do JSON",
          unexpected);
    }
    List<ChecklistItem> items = new ArrayList<>();
    for (Entry entry : entries) {
      items.add(new ChecklistItem(new ChecklistItemId(entry.id()),
          entry.text(), entry.done()));
    }
    return new Checklist(items);
  }
}
