package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;

class JsonSchemaCardFieldsValidatorTest {

  private static final CardFields ORDER = new CardFields(List.of(
      new CardField("invoice", "Nota fiscal", CardFieldKind.TEXT, List.of(),
          Optional.empty(), true),
      new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
          Optional.empty(), false),
      new CardField("delivery", "Entrega", CardFieldKind.DATE, List.of(),
          Optional.empty(), false),
      new CardField("paid", "Pago", CardFieldKind.BOOLEAN, List.of(),
          Optional.empty(), false),
      new CardField("urgency", "Urgência", CardFieldKind.OPTIONS,
          List.of("baixa", "alta"), Optional.empty(), false)));

  private final JsonSchemaCardFieldsValidator validator = new JsonSchemaCardFieldsValidator();

  private List<FieldRefusal> refusals(Map<String, Object> values) {
    return validator.refusals(ORDER, values);
  }

  @Test
  void acceptsAValueOfEachKindOfField() {
    assertEquals(List.of(),
        refusals(Map.of("invoice", "NF-1", "amount", new BigDecimal("12.50"),
            "delivery", "2026-12-24", "paid", true, "urgency", "alta")));
  }

  @Test
  void acceptsTheRequiredFieldAlone() {
    assertEquals(List.of(), refusals(Map.of("invoice", "NF-1")));
  }

  @Test
  void refusesTheMissingRequiredField() {
    assertEquals(
        List.of(new FieldRefusal("invoice", "Preencha o campo Nota fiscal.")),
        refusals(Map.of()));
  }

  @Test
  void refusesAValueOfAnotherTypeForEachKind() {
    assertEquals(List.of(
        new FieldRefusal("amount", "O campo Valor recebe um número."),
        new FieldRefusal("invoice", "O campo Nota fiscal recebe um texto."),
        new FieldRefusal("paid",
            "O campo Pago recebe sim ou não (true ou false).")),
        refusals(Map.of("invoice", new BigDecimal("1"), "amount", "dez",
            "paid", "sim")));
  }

  @Test
  void refusesADateOutsideTheFormatOrTheCalendar() {
    String expected = "O campo Entrega recebe uma data no formato"
        + " AAAA-MM-DD.";

    assertEquals(List.of(new FieldRefusal("delivery", expected)),
        refusals(Map.of("invoice", "NF-1", "delivery", "24/12/2026")));
    assertEquals(List.of(new FieldRefusal("delivery", expected)),
        refusals(Map.of("invoice", "NF-1", "delivery", "2026-02-30")));
  }

  @Test
  void refusesAnOptionOutsideTheList() {
    assertEquals(List.of(new FieldRefusal("urgency",
        "O campo Urgência aceita só uma destas opções: baixa, alta.")),
        refusals(Map.of("invoice", "NF-1", "urgency", "média")));
  }

  @Test
  void refusesAnEmptyTextAndATextTooLong() {
    assertEquals(List.of(new FieldRefusal("invoice",
        "O campo Nota fiscal não fica vazio; para tirar o valor, mande"
            + " null.")),
        refusals(Map.of("invoice", "")));
    assertEquals(List.of(new FieldRefusal("invoice",
        "O campo Nota fiscal tem no máximo 1000 caracteres.")),
        refusals(Map.of("invoice", "x".repeat(1_001))));
  }

  @Test
  void refusesAFieldThatTheTypeDoesNotHave() {
    assertEquals(List.of(new FieldRefusal("color",
        "O tipo do cartão não tem este campo.")),
        refusals(Map.of("invoice", "NF-1", "color", "azul")));
  }

  @Test
  void refusesAnObjectOrAListAsTheValueOfAField() {
    assertEquals(List.of(
        new FieldRefusal("amount", "O campo Valor recebe um número."),
        new FieldRefusal("invoice", "O campo Nota fiscal recebe um texto.")),
        refusals(Map.of("invoice", Map.of("number", "NF-1"), "amount",
            List.of(1))));
  }

  @Test
  void refusesEveryValueOfACardWithoutFields() {
    assertEquals(List.of(new FieldRefusal("invoice",
        "O tipo do cartão não tem este campo.")),
        validator.refusals(CardFields.none(), Map.of("invoice", "NF-1")));
  }
}
