package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeAdded;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeFieldsDefined;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRecolored;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRemoved;
import dev.processplatform.board.core.domain.model.CardTypeFact.CardTypeRenamed;

/**
 * Tipo de cartão do catálogo de um quadro, como "Pedido" ou "Patrimônio", com
 * os campos que os cartões dele preenchem (ADR 0035).
 *
 * <p>
 * NOTE: {@code usage} conta os cartões do tipo, inclusive os arquivados; muda
 * só na gravação que troca o tipo de um cartão, sem tocar na revisão, e o tipo
 * em uso não sai do catálogo. {@code createdAt} dá a ordem do catálogo. Cada
 * mudança devolve o tipo novo e o fato dela; a que não muda nada não tem fato.
 */
public record CardType(CardTypeId id, BoardId board, String name, Color color,
    CardFields fields, int usage, Instant createdAt, Revision revision) {

  public static final int NAME_MAX_LENGTH = 80;

  public CardType {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(color, "color");
    Objects.requireNonNull(fields, "fields");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(revision, "revision");
    name = Text.required(name, "O nome do tipo de cartão é obrigatório");
    if (name.length() > NAME_MAX_LENGTH) {
      throw BoardError.invalidInput("O nome do tipo de cartão tem no máximo "
          + NAME_MAX_LENGTH + " caracteres");
    }
    if (usage < 0) {
      throw new IllegalArgumentException(
          "a contagem de cartões do tipo não pode ser negativa: " + usage);
    }
  }

  public static Change<CardType> create(CardTypeId id, BoardId board,
      String name, Color color, CardFields fields, Authorship by) {
    CardType created = new CardType(id, board, name, color, fields, 0, by.at(),
        Revision.unsaved());
    return Change.of(created,
        new CardTypeAdded(by.occurrence(id.value()), board.value(),
            created.name(), color.value(), fields.names()));
  }

  public Change<CardType> rename(String newName, Authorship by) {
    CardType renamed = new CardType(id, board, newName, color, fields, usage,
        createdAt, revision);
    if (renamed.name().equals(name)) {
      return Change.none(this);
    }
    return Change.of(renamed,
        new CardTypeRenamed(by.occurrence(id.value()), renamed.name()));
  }

  public Change<CardType> recolor(Color newColor, Authorship by) {
    if (newColor == color) {
      return Change.none(this);
    }
    CardType recolored = new CardType(id, board, name, newColor, fields, usage,
        createdAt, revision);
    return Change.of(recolored,
        new CardTypeRecolored(by.occurrence(id.value()), newColor.value()));
  }

  /**
   * Troca os campos do tipo. Os cartões guardam os valores que já tinham; os
   * de campos que o tipo não tem mais saem quando os campos do cartão são
   * gravados de novo.
   */
  public Change<CardType> defineFields(CardFields newFields, Authorship by) {
    if (newFields.equals(fields)) {
      return Change.none(this);
    }
    CardType defined = new CardType(id, board, name, color, newFields, usage,
        createdAt, revision);
    return Change.of(defined, new CardTypeFieldsDefined(
        by.occurrence(id.value()), newFields.names()));
  }

  /** Tira o tipo do catálogo; recusa o que algum cartão ainda usa. */
  public Change<CardType> remove(Authorship by) {
    if (usage > 0) {
      throw BoardError.cardTypeInUse("O tipo " + name + " ainda é usado por "
          + usage + " cartões, contando os arquivados, e não pode ser"
          + " removido.");
    }
    return Change.of(this, new CardTypeRemoved(by.occurrence(id.value())));
  }

  /**
   * O nome como o catálogo compara tipos: sem espaços nas pontas, maiúsculas e
   * acentos.
   */
  public String nameKey() {
    return Text.key(name);
  }
}
