package dev.processplatform.board.core.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;

/**
 * Um validador simples para os casos de uso: recusa o campo que o tipo não
 * tem, o obrigatório sem valor, o valor de outro tipo e a opção fora da
 * lista. O recorte inteiro, com o validador de JSON Schema, é testado no
 * adaptador.
 */
public class SimpleFieldsValidator implements CardFieldsValidator {

  @Override
  public List<FieldRefusal> refusals(CardFields fields,
      Map<String, Object> values) {
    List<FieldRefusal> refused = new ArrayList<>();
    for (Map.Entry<String, Object> value : values.entrySet()) {
      Optional<CardField> field = fields.find(value.getKey());
      if (field.isEmpty()) {
        refused.add(new FieldRefusal(value.getKey(), "desconhecido"));
      } else if (!fits(field.get(), value.getValue())) {
        refused.add(new FieldRefusal(value.getKey(), "fora do tipo"));
      }
    }
    for (CardField field : fields.fields()) {
      if (field.required() && !values.containsKey(field.name())) {
        refused.add(new FieldRefusal(field.name(), "obrigatório"));
      }
    }
    return refused;
  }

  private static boolean fits(CardField field, Object value) {
    if (field.kind() == CardFieldKind.NUMBER) {
      return value instanceof BigDecimal;
    }
    if (field.kind() == CardFieldKind.BOOLEAN) {
      return value instanceof Boolean;
    }
    if (field.kind() == CardFieldKind.OPTIONS) {
      return field.options().contains(value);
    }
    return value instanceof String;
  }
}
