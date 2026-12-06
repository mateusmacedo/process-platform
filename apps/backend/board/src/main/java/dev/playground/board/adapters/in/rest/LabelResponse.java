package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Label;

/** Etiqueta do catálogo do quadro; {@code color} é o nome do painel. */
public record LabelResponse(String id, String name, String color) {

  static LabelResponse of(Label label) {
    return new LabelResponse(label.id().value(), label.name(),
        label.color().value());
  }
}
