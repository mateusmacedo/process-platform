package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.RunEffect;

/**
 * A borda que interrompeu uma atividade no passo: a etapa a que ela está
 * anexada, quem ela é, o que a acionou e a mensagem que ela recebeu, que falta
 * ({@code null}) nos outros gatilhos.
 */
record Interruption(String step, String exception, String exceptionName,
    String trigger, String messageName) {

  /** O gatilho da exceção que uma pessoa registrou. */
  static final String PERSON = "person";
  private static final String SEPARATOR = "/";

  /**
   * A borda que tirou a etapa do endereço, a da própria etapa ou a de um bloco
   * que a envolve; vazio quando ela saiu por outro motivo.
   */
  static Optional<Interruption> of(String ref, List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      Interruption found = in(effect);
      if (found != null && found.covers(ref)) {
        return Optional.of(found);
      }
    }
    return Optional.empty();
  }

  private boolean covers(String ref) {
    return ref.equals(step) || ref.startsWith(step + SEPARATOR);
  }

  private static Interruption in(RunEffect effect) {
    return switch (effect) {
      case RunEffect.BoundaryTriggered by when by.interrupting() ->
        new Interruption(by.step(), by.exception(), by.exceptionName(),
            by.trigger().value(), null);
      case RunEffect.ErrorCaught by ->
        new Interruption(by.step(), by.exception(), by.exceptionName(),
            EventDefinition.Type.ERROR.value(), null);
      case RunEffect.EscalationCaught by when by.interrupting() ->
        new Interruption(by.step(), by.exception(), by.exceptionName(),
            EventDefinition.Type.ESCALATION.value(), null);
      case RunEffect.SignalCaught by when by.interrupting() ->
        new Interruption(by.step(), by.exception(), by.exceptionName(),
            EventDefinition.Type.SIGNAL.value(), null);
      case RunEffect.MessageCaught by when by.interrupting() ->
        new Interruption(by.step(), by.exception(), by.exceptionName(),
            EventDefinition.Type.MESSAGE.value(), by.messageName());
      case RunEffect.ExceptionRaised by when by.interrupting() ->
        new Interruption(by.step(), by.exception(), by.exceptionName(), PERSON,
            null);
      default -> null;
    };
  }
}
