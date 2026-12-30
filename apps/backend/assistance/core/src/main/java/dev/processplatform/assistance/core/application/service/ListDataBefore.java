package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.DesignReading;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.ToolResult;

/** Os dados que existem antes de um bloco do recorte guardado. */
public final class ListDataBefore {

  private final AnswerLimits limits;

  public ListDataBefore(AnswerLimits limits) {
    this.limits = limits;
  }

  public ToolResult execute(Suggestion attempted, String nodeId) {
    return Readings.of(DesignReading.of(attempted).dataBefore(nodeId), limits);
  }
}
