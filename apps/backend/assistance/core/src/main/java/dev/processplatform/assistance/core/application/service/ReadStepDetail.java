package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.DesignReading;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.ToolResult;

/**
 * Um bloco do recorte guardado, pela lista de campos do pedido ao modelo.
 * Serve a {@code read_step} e a {@code read_decision}.
 */
public final class ReadStepDetail {

  private final AnswerLimits limits;

  public ReadStepDetail(AnswerLimits limits) {
    this.limits = limits;
  }

  public ToolResult execute(Suggestion attempted, String nodeId) {
    return Readings.of(DesignReading.of(attempted).step(nodeId), limits);
  }
}
