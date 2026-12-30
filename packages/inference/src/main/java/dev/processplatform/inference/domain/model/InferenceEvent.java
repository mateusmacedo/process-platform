package dev.processplatform.inference.domain.model;

import java.time.Duration;
import java.util.Objects;

/** O que chega durante uma volta, na ordem em que o fornecedor entrega. */
public sealed interface InferenceEvent {

  /** Uma chamada completa; nunca um pedaço dela. */
  record ToolRequested(ToolCall call) implements InferenceEvent {

    public ToolRequested {
      Objects.requireNonNull(call, "call");
    }
  }

  /**
   * O fim da volta, o último evento. A espera pedida pelo fornecedor é zero
   * quando ele não a informa.
   *
   * <p>
   * INVARIANT: {@code LIMITED}, {@code UNAVAILABLE} e {@code MISCONFIGURED} só
   * saem quando nada foi gerado, e o consumo {@link InferenceUsage#NONE} é
   * custo zero. Prazo estourado ou entrega cortada no meio não emitem este
   * evento.
   */
  record TurnEnded(TurnStatus status, InferenceUsage usage,
      Duration retryAfter) implements InferenceEvent {

    public TurnEnded {
      Objects.requireNonNull(status, "status");
      Objects.requireNonNull(usage, "usage");
      Objects.requireNonNull(retryAfter, "retryAfter");
    }
  }
}
