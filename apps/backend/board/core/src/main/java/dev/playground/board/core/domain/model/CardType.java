package dev.playground.board.core.domain.model;

import java.util.Objects;

/**
 * Tipo de cartão do catálogo de um quadro, como "Pedido" ou "Patrimônio".
 *
 * <p>
 * NOTE: os campos de cada tipo, no recorte de JSON Schema do ADR 0035, entram
 * junto com a validação deles.
 */
public record CardType(CardTypeId id, BoardId board, String name, Color color,
    Revision revision) {

  public CardType {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(color, "color");
    Objects.requireNonNull(revision, "revision");
    name = Text.required(name, "O nome do tipo de cartão é obrigatório");
  }

  public static CardType create(CardTypeId id, BoardId board, String name,
      Color color) {
    return new CardType(id, board, name, color, Revision.unsaved());
  }

  public CardType renamed(String newName) {
    return new CardType(id, board, newName, color, revision);
  }

  public CardType withColor(Color newColor) {
    return new CardType(id, board, name, newColor, revision);
  }
}
