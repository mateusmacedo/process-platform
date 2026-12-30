package dev.processplatform.inference;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;

/**
 * Uma volta escrita de antemão: as chamadas, o fim e a pausa antes de cada
 * evento. Pausa zero entrega tudo de uma vez.
 *
 * <p>
 * NOTE: {@code afterReading} vazio vale sempre. Com um trecho, as chamadas só
 * saem se algum resultado anterior o contém: é o modelo que obedece ao que leu.
 */
public record ScriptedTurn(List<ScriptedCall> calls, TurnStatus status,
    InferenceUsage usage, Duration pause, String afterReading) {

  public ScriptedTurn {
    calls = List.copyOf(calls);
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(usage, "usage");
    Objects.requireNonNull(pause, "pause");
    Objects.requireNonNull(afterReading, "afterReading");
  }
}
