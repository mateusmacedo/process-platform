package dev.processplatform.run.core.domain.model;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a resolução traz da conferência por API: o motor que diz o que o
 * formulário oculta e os vereditos, pelo endereço do campo.
 */
public record ResolutionChecks(Optional<ExpressionEngine> expressions,
    Map<String, FieldVerdict> verdicts) {

  /** Sem vereditos: só passa o que não tem campo a conferir. */
  public static final ResolutionChecks NONE = new ResolutionChecks(
      Optional.empty(), Map.of());

  public ResolutionChecks {
    Objects.requireNonNull(expressions, "expressions");
    verdicts = Map.copyOf(verdicts);
  }
}
