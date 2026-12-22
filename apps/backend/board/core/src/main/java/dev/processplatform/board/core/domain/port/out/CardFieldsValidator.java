package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFields;

/**
 * Confere os valores dos campos de um cartão contra os campos do tipo dele, no
 * recorte de JSON Schema do ADR 0035.
 *
 * <p>
 * NOTE: os valores chegam como saíram do JSON do pedido (texto, número, sim ou
 * não, lista ou objeto). Devolve um campo recusado por nome, com o motivo
 * seguro para exibir, e a lista vazia quando os valores servem. Além do
 * recorte, recusa o campo que o tipo não tem, o texto vazio e o texto acima
 * de {@link CardField#TEXT_MAX_LENGTH} caracteres. Não faz I/O: é síncrono.
 */
public interface CardFieldsValidator {

  List<FieldRefusal> refusals(CardFields fields, Map<String, Object> values);
}
