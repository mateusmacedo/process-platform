package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;

/**
 * O catálogo de etiquetas do quadro, gravado como texto JSON no item dele.
 *
 * <p>
 * WHY: o JSON guarda a ordem do catálogo, que é a da tela, como o esquema dos
 * campos do tipo ({@link FieldsJson}).
 */
final class LabelsJson {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<List<Entry>> ENTRIES = new TypeReference<>() {
  };

  record Entry(String id, String name, String color) {
  }

  private LabelsJson() {
  }

  static String write(BoardLabels labels) {
    List<Entry> entries = new ArrayList<>();
    for (Label label : labels.ordered()) {
      entries.add(new Entry(label.id().value(), label.name(),
          label.color().value()));
    }
    try {
      return JSON.writeValueAsString(entries);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("etiquetas sem forma de JSON",
          unexpected);
    }
  }

  static BoardLabels read(String json) {
    List<Entry> entries;
    try {
      entries = JSON.readValue(json, ENTRIES);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("etiquetas gravadas fora do JSON",
          unexpected);
    }
    List<Label> labels = new ArrayList<>();
    for (Entry entry : entries) {
      labels.add(new Label(new LabelId(entry.id()), entry.name(),
          Color.of(entry.color())));
    }
    return new BoardLabels(labels);
  }
}
