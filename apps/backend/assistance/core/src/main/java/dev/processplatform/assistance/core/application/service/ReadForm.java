package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.DesignReading;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.ToolResult;

/**
 * O formulário de um bloco do recorte guardado, ou um campo dele. Serve a
 * {@code read_form} e a {@code read_field}.
 */
public final class ReadForm {

  private final AnswerLimits limits;

  public ReadForm(AnswerLimits limits) {
    this.limits = limits;
  }

  /**
   * @param fieldId
   *          o campo pedido, ou vazio para o formulário inteiro
   */
  public ToolResult execute(Suggestion attempted, String nodeId,
      String fieldId) {
    return Readings.of(DesignReading.of(attempted).form(nodeId, fieldId),
        limits);
  }
}
