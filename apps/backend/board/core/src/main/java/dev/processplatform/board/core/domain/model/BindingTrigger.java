package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que inicia o processo do vínculo: o cartão que uma pessoa põe na coluna
 * ({@link ByColumn}) ou um evento do próprio processo ({@link ByEvent}).
 */
public sealed interface BindingTrigger {

  /**
   * A coluna de início: aquela em que a pessoa põe o cartão ou aquela em que
   * o cartão da ocorrência do evento nasce.
   */
  ColumnId column();

  /** Os cartões do vínculo, pelo tipo. */
  CardTypeMatch cardType();

  /** O gatilho com o nome que o {@code binding.activated.v1} publica. */
  String value();

  /** Diz se o cartão, na coluna em que está agora, dispara o gatilho. */
  boolean firesFor(Card card);

  /**
   * O cartão que uma pessoa põe na coluna ({@value #EVENT} de origem
   * {@value #ORIGIN}), filtrado pelo tipo. O movimento feito por uma regra do
   * quadro ou pelo processo não dispara. {@code start} é o Início sem gatilho
   * escolhido na ativação, vazio quando o processo só tem um.
   */
  record ByColumn(ColumnId column, CardTypeMatch cardType,
      Optional<String> start) implements BindingTrigger {

    public static final String VALUE = "column";
    public static final String EVENT = "card.enteredColumn";
    public static final String ORIGIN = "human";

    public ByColumn {
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(cardType, "cardType");
      Objects.requireNonNull(start, "start");
    }

    /** O gatilho que começa pelo único Início sem gatilho do processo. */
    public ByColumn(ColumnId column, CardTypeMatch cardType) {
      this(column, cardType, Optional.empty());
    }

    @Override
    public String value() {
      return VALUE;
    }

    @Override
    public boolean firesFor(Card card) {
      return card.isIn(column) && cardType.accepts(card.type());
    }

    /** Diz se os dois disparam com o mesmo cartão na mesma coluna. */
    public boolean firesWith(ByColumn other) {
      return column.equals(other.column) && cardType.equals(other.cardType);
    }
  }

  /**
   * A ocorrência de um evento que inicia o processo: tempo, sinal ou
   * mensagem. O {@code run} a percebe e pede o cartão, que nasce em
   * {@code column}, no tipo padrão. Nenhuma pessoa dispara este gatilho.
   */
  record ByEvent(ColumnId column) implements BindingTrigger {

    public static final String VALUE = "event";
    public static final String EVENT = "process.startOccurred";
    public static final String ORIGIN = "system";

    public ByEvent {
      Objects.requireNonNull(column, "column");
    }

    @Override
    public CardTypeMatch cardType() {
      return CardTypeMatch.standard();
    }

    @Override
    public String value() {
      return VALUE;
    }

    @Override
    public boolean firesFor(Card card) {
      return false;
    }
  }
}
