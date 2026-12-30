package dev.processplatform.assistance.core.application.service;

import java.util.Map;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.inference.domain.model.ToolResult;

/** A resposta de uma leitura: o que existe e cabe, ou a recusa com o código. */
final class Readings {

  private Readings() {
  }

  static ToolResult of(Optional<Map<String, Object>> found,
      AnswerLimits limits) {
    return found.map(limits::reading)
        .orElseGet(() -> ToolResult.refused("unknown_reference"));
  }
}
