package dev.processplatform.board.core.domain.model;

import java.util.Objects;

import dev.processplatform.board.core.BoardError;

/** Etiqueta do catálogo de um quadro; os cartões guardam só o id dela. */
public record Label(LabelId id, String name, Color color) {

  public static final int NAME_MAX_LENGTH = 80;

  public Label {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(color, "color");
    name = Text.required(name, "O nome da etiqueta é obrigatório");
    if (name.length() > NAME_MAX_LENGTH) {
      throw BoardError.invalidInput("O nome da etiqueta tem no máximo "
          + NAME_MAX_LENGTH + " caracteres");
    }
  }

  /**
   * O nome como o catálogo compara etiquetas: sem espaços nas pontas, sem
   * acentos e em minúsculas, como o painel.
   */
  String nameKey() {
    return Text.key(name);
  }
}
