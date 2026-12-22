package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.Label;

/** Etiqueta do catálogo do quadro; {@code color} é o nome do painel. */
public record LabelResponse(String id, String name, String color) {

  static LabelResponse of(Label label) {
    return new LabelResponse(label.id().value(), label.name(),
        label.color().value());
  }
}
