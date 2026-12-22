package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class SetFieldLiteralTest {

  @Test
  void aBooleanFieldReadsTrueAndFalseOnly() {
    CardField paid = field(CardFieldKind.BOOLEAN);

    assertEquals(Optional.of(Boolean.TRUE),
        SetFieldLiteral.valueFor(paid, "true"));
    assertEquals(Optional.of(Boolean.FALSE),
        SetFieldLiteral.valueFor(paid, "false"));
    assertFalse(SetFieldLiteral.valueFor(paid, "sim").isPresent());
  }

  @Test
  void aNumberFieldReadsADecimalAndRefusesText() {
    CardField amount = field(CardFieldKind.NUMBER);

    assertEquals(Optional.of(new BigDecimal("10.5")),
        SetFieldLiteral.valueFor(amount, "10.5"));
    assertFalse(SetFieldLiteral.valueFor(amount, "dez").isPresent());
  }

  @Test
  void aTextFieldKeepsTheLiteralAsItIs() {
    assertEquals(Optional.of("texto"),
        SetFieldLiteral.valueFor(field(CardFieldKind.TEXT), "texto"));
    assertEquals(Optional.of("2026-12-17"),
        SetFieldLiteral.valueFor(field(CardFieldKind.DATE), "2026-12-17"));
  }

  @Test
  void theConverterRefusesNullArguments() {
    assertThrows(NullPointerException.class,
        () -> SetFieldLiteral.valueFor(null, "x"));
    var text = field(CardFieldKind.TEXT);
    assertThrows(NullPointerException.class,
        () -> SetFieldLiteral.valueFor(text, null));
  }

  @Test
  void theLiteralOfAnOptionsFieldStaysText() {
    assertTrue(SetFieldLiteral.valueFor(field(CardFieldKind.OPTIONS), "alta")
        .isPresent());
  }

  private static CardField field(CardFieldKind kind) {
    List<String> options = kind == CardFieldKind.OPTIONS
        ? List.of("a")
        : List.of();
    return new CardField("campo", "Campo", kind, options, Optional.empty(),
        false);
  }
}
