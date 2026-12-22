package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;

/**
 * Confere os valores pedidos contra os campos do tipo do cartão, pela porta
 * {@link CardFieldsValidator}, e recusa com {@code invalid_card_fields} os
 * que não servem (ADR 0035).
 */
final class CardFieldsCheck {

  private CardFieldsCheck() {
  }

  static CardFieldValues require(CardFieldsValidator validator,
      CardFields fields, Map<String, Object> values) {
    List<FieldRefusal> refused = validator.refusals(fields, values);
    if (!refused.isEmpty()) {
      throw BoardError.invalidCardFields(
          "Os valores dos campos não servem ao tipo do cartão.", refused);
    }
    return new CardFieldValues(values);
  }
}
