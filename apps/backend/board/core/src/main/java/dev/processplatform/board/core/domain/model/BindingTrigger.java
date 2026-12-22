package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * O gatilho do vínculo: o cartão que uma pessoa põe na coluna
 * ({@value #EVENT} de origem {@value #ORIGIN}), filtrado pelo tipo. O
 * movimento feito por uma regra do quadro ou pelo processo não dispara.
 */
public record BindingTrigger(ColumnId column, CardTypeMatch cardType) {

  public static final String EVENT = "card.enteredColumn";
  public static final String ORIGIN = "human";

  public BindingTrigger {
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(cardType, "cardType");
  }

  /** Diz se o cartão, na coluna em que está agora, dispara o gatilho. */
  public boolean firesFor(Card card) {
    return card.isIn(column) && cardType.accepts(card.type());
  }
}
