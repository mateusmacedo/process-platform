package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** As portas que guardam, avaliam e validam as regras de uma automação. */
public record AutomationRulePorts(Automations automations,
    ExpressionEngine engine, CardFieldsValidator validator) {

  public AutomationRulePorts {
    Objects.requireNonNull(automations, "automations");
    Objects.requireNonNull(engine, "engine");
    Objects.requireNonNull(validator, "validator");
  }
}
