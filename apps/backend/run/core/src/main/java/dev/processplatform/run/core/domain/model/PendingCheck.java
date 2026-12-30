package dev.processplatform.run.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.PendingQuestion;

/**
 * Um valor preenchido que ainda precisa do veredito da API. {@code address} é o
 * id do campo ou o endereço da célula do grupo.
 */
public record PendingCheck(String address, FieldCheck check, String value)
    implements
      PendingQuestion {

  public PendingCheck {
    Texts.require(address, "o endereço do campo");
    Objects.requireNonNull(check, "check");
    Objects.requireNonNull(value, "value");
  }
}
