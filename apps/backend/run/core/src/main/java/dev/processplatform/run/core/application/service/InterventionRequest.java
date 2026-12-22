package dev.processplatform.run.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.CommandRequest;

/**
 * O pedido de cancelar, pausar ou retomar que uma pessoa faz pela API: a
 * execução, o motivo, quando dado, e o pedido de escrita.
 */
public record InterventionRequest(RunTarget target, Optional<String> reason,
    CommandRequest request) {

  public InterventionRequest {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(request, "request");
  }
}
