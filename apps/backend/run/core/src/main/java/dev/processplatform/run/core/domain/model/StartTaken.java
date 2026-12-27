package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O Início do processo por onde a execução começou, escolhido no vínculo ou
 * cujo evento ocorreu: a etapa e o nome dela no desenho, o gatilho
 * ({@code timer}, {@code signal} ou {@code message}), que falta no Início
 * simples, e o nome do sinal ou da mensagem, que falta também no tempo.
 *
 * <p>
 * NOTE: só o nome do evento fica aqui; os valores que ele trouxe são dados do
 * processo e nunca vão para a projeção do começo.
 */
public record StartTaken(String step, String stepName,
    Optional<String> trigger, Optional<String> eventName) {

  public StartTaken {
    Texts.require(step, "o Início");
    Texts.require(stepName, "o nome do Início");
    Objects.requireNonNull(trigger, "trigger");
    Objects.requireNonNull(eventName, "eventName");
  }
}
