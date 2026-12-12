package dev.playground.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Fato da execução, no passado, com dados simples.
 *
 * <p>
 * NOTE: {@code type()} segue {@code <agregado>.<fato>.v<n>}, o tipo do envelope
 * da outbox (ADR 0032). Saem do serviço os fatos com esquema em
 * {@code packages/contracts} ({@code task.dispatched.v1},
 * {@code card.milestone-requested.v1}, {@code run.paused.v1},
 * {@code run.resumed.v1}, {@code run.closed.v1},
 * {@code run.decision-rejected.v1} e {@code task.withdrawn.v1}) e os três
 * comandos internos que vão ao
 * worker pela fila de entrada ({@code run.cancel-requested.v1},
 * {@code run.pause-requested.v1} e {@code run.resume-requested.v1}, ADR
 * 0040); os demais ficam na execução. O {@code aggregateId} de todos é o
 * {@code runId}.
 */
public sealed interface RunFact {

  Occurrence occurrence();

  String type();

  record RunStarted(Occurrence occurrence, String cardId, String boardId,
      String processId, int processVersion, String bindingKey,
      int bindingVersion, String trigger) implements RunFact {

    @Override
    public String type() {
      return "run.started.v1";
    }
  }

  /**
   * NOTE: {@code assignee} e {@code dueAt} faltam na tarefa de qualquer
   * membro e na que não vence; a mensagem os leva só quando existem.
   */
  record TaskDispatched(Occurrence occurrence, String taskId,
      String activationId, String cardId, String boardId, String processId,
      int processVersion, String step, String stepName, TaskForm form,
      Optional<TaskAssignee> assignee, Optional<Instant> dueAt)
      implements
        RunFact {

    @Override
    public String type() {
      return "task.dispatched.v1";
    }
  }

  record StepDecided(Occurrence occurrence, Optional<String> activationId,
      String step, String stepName, List<String> exits) implements RunFact {

    public StepDecided {
      exits = List.copyOf(exits);
    }

    @Override
    public String type() {
      return "run.step-decided.v1";
    }
  }

  record MilestoneRequested(Occurrence occurrence, String activationId,
      String cardId, String boardId, String milestone) implements RunFact {

    @Override
    public String type() {
      return "card.milestone-requested.v1";
    }
  }

  /**
   * NOTE: {@code result} é a resposta do {@code board} ({@code applied} ou
   * {@code refused}), com a coluna e, na recusa, o motivo, que a linha do
   * tempo mostra.
   */
  record MilestoneSettled(Occurrence occurrence, String activationId,
      String milestone, String result, String columnId,
      Optional<String> reason) implements RunFact {

    @Override
    public String type() {
      return "run.milestone-settled.v1";
    }
  }

  record CancellationRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.cancel-requested.v1";
    }
  }

  record PauseRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.pause-requested.v1";
    }
  }

  record ResumeRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.resume-requested.v1";
    }
  }

  record RunPaused(Occurrence occurrence) implements RunFact {

    @Override
    public String type() {
      return "run.paused.v1";
    }
  }

  record RunResumed(Occurrence occurrence) implements RunFact {

    @Override
    public String type() {
      return "run.resumed.v1";
    }
  }

  record RunClosed(Occurrence occurrence, String cardId, String boardId,
      String cause, Optional<Outcome> outcome, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.closed.v1";
    }
  }

  record DecisionRejected(Occurrence occurrence, String taskId, String reason,
      Optional<String> message) implements RunFact {

    @Override
    public String type() {
      return "run.decision-rejected.v1";
    }
  }

  /**
   * A etapa de uma tarefa fechou sem a decisão da pessoa: uma exceção
   * interruptiva ou o prazo de uma exceção a interrompeu
   * ({@code interrupted}), o caminho dela terminou ({@code path_ended}) ou o
   * prazo da tarefa venceu e a etapa seguiu o caminho de vencimento
   * ({@code expired}).
   */
  record TaskWithdrawn(Occurrence occurrence, String taskId,
      String activationId, String reason) implements RunFact {

    @Override
    public String type() {
      return "task.withdrawn.v1";
    }
  }
}
