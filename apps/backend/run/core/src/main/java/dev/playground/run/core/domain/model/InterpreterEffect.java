package dev.playground.run.core.domain.model;

import java.time.Instant;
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

  /**
   * NOTE: {@code assignee} é o responsável já resolvido, e falta quando a
   * tarefa é de qualquer membro com a permissão; {@code dueAt} é o instante
   * em que ela vence, e falta quando a etapa não tem prazo.
   */
  record StepOpened(ActivationId activation, String step, String stepName,
      TaskForm form, Optional<TaskAssignee> assignee, Optional<Instant> dueAt)
      implements
        InterpreterEffect {

    public StepOpened {
      requireActivation(activation);
      requireStep(step, stepName);
      Objects.requireNonNull(form, "form");
      Objects.requireNonNull(assignee, "assignee");
      Objects.requireNonNull(dueAt, "dueAt");
    }
  }

  record DecisionTaken(Optional<ActivationId> activation, String step,
      String stepName, List<String> exits) implements InterpreterEffect {

    public DecisionTaken {
      requireActivation(activation);
      requireStep(step, stepName);
      exits = List.copyOf(exits);
    }
  }

  record MilestoneReached(ActivationId activation, String step,
      String stepName, String milestone) implements InterpreterEffect {

    public MilestoneReached {
      requireActivation(activation);
      requireStep(step, stepName);
      Texts.require(milestone, "a chave do marco");
    }
  }

  /** O workflow seguiu depois da resposta do {@code board} ao marco. */
  record MilestoneSettled(ActivationId activation, MilestoneResult answer)
      implements
        InterpreterEffect {

    public MilestoneSettled {
      requireActivation(activation);
      Objects.requireNonNull(answer, "answer");
    }
  }

  /**
   * A etapa de uma pessoa saiu sem a decisão dela: uma exceção interruptiva
   * ou o prazo de uma exceção a interrompeu, o caminho dela terminou ou o
   * prazo da própria tarefa venceu.
   */
  record StepWithdrawn(ActivationId activation, String step, String stepName,
      Reason reason) implements InterpreterEffect {

    public enum Reason {
      INTERRUPTED("interrupted"),
      PATH_ENDED("path_ended"),
      EXPIRED("expired");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }
    }

    public StepWithdrawn {
      requireActivation(activation);
      requireStep(step, stepName);
      Objects.requireNonNull(reason, "reason");
    }
  }

  /** Não sobrou ficha: a execução chegou ao fim com o desfecho. */
  record Finished(Outcome outcome) implements InterpreterEffect {

    public Finished {
      Objects.requireNonNull(outcome, "outcome");
    }
  }

  private static void requireActivation(Object activation) {
    Objects.requireNonNull(activation, "activation");
  }

  /** Toda etapa projetada tem o endereço no desenho e o nome na tela. */
  private static void requireStep(String step, String stepName) {
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
  }
}
