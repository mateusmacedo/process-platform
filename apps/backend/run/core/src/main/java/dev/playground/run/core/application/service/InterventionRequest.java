package dev.playground.run.core.application.service;

import dev.playground.run.core.domain.model.CommandRequest;
import java.util.Objects;
import java.util.Optional;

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
