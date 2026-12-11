package dev.playground.run.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O que o workflow manda projetar depois de um passo do interpretador, já na
 * língua da execução: a etapa aberta para uma pessoa, a decisão tomada, a
 * etapa que saiu sem decisão, o marco alcançado, o marco resolvido e o fim.
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa no desenho e {@code stepName} o
 * nome na tela. A decisão tomada por uma pessoa fecha a ativação dela; a que
 * a regra tomou sozinha não tem ativação.
 */
public sealed interface InterpreterEffect {

  record StepOpened(ActivationId activation, String step, String stepName,
      TaskForm form) implements InterpreterEffect {

    public StepOpened {
      Objects.requireNonNull(activation, "activation");
      Texts.require(step, "a etapa");
      Texts.require(stepName, "o nome da etapa");
      Objects.requireNonNull(form, "form");
    }
  }

  record DecisionTaken(Optional<ActivationId> activation, String step,
      String stepName, List<String> exits) implements InterpreterEffect {

    public DecisionTaken {
      Objects.requireNonNull(activation, "activation");
      Texts.require(step, "a etapa");
      Texts.require(stepName, "o nome da etapa");
      exits = List.copyOf(exits);
    }
  }

  record MilestoneReached(ActivationId activation, String step,
      String stepName, String milestone) implements InterpreterEffect {

    public MilestoneReached {
      Objects.requireNonNull(activation, "activation");
      Texts.require(step, "a etapa");
      Texts.require(stepName, "o nome da etapa");
      Texts.require(milestone, "a chave do marco");
    }
  }

  /** O workflow seguiu depois da resposta do {@code board} ao marco. */
  record MilestoneSettled(ActivationId activation, MilestoneResult answer)
      implements
        InterpreterEffect {

    public MilestoneSettled {
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(answer, "answer");
    }
  }

  /**
   * A etapa de uma pessoa saiu sem a decisão dela: uma exceção interruptiva
   * ou o prazo a interrompeu, ou o caminho dela terminou.
   */
  record StepWithdrawn(ActivationId activation, String step, String stepName,
      Reason reason) implements InterpreterEffect {

    public enum Reason {
      INTERRUPTED("interrupted"),
      PATH_ENDED("path_ended");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }
    }

    public StepWithdrawn {
      Objects.requireNonNull(activation, "activation");
      Texts.require(step, "a etapa");
      Texts.require(stepName, "o nome da etapa");
      Objects.requireNonNull(reason, "reason");
    }
  }

  /** Não sobrou ficha: a execução chegou ao fim com o desfecho. */
  record Finished(Outcome outcome) implements InterpreterEffect {

    public Finished {
      Objects.requireNonNull(outcome, "outcome");
    }
  }
}
