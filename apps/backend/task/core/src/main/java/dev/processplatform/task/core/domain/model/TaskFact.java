package dev.processplatform.task.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fato da tarefa, no passado, com dados simples.
 *
 * <p>
 * NOTE: {@code type()} segue {@code <agregado>.<fato>.v<n>}, o tipo do envelope
 * da outbox (ADR 0032). Só o {@code task.decided.v1} tem esquema em
 * {@code packages/contracts} e sai do serviço; os demais ficam na tarefa. O
 * {@code aggregateId} de todos é o {@code taskId}.
 */
public sealed interface TaskFact {

  Occurrence occurrence();

  String type();

  /**
   * NOTE: {@code candidateCount} é quantos candidatos a tarefa tem ao abrir: 1
   * também na de qualquer membro, e 0 só na que ninguém pode assumir.
   */
  record TaskOpened(Occurrence occurrence, String runId, String activationId,
      String cardId, String boardId, String processId, int processVersion,
      String step, String stepName, int priority, int candidateCount)
      implements
        TaskFact {

    /** A tarefa aberta para um candidato só. */
    public TaskOpened(Occurrence occurrence, String runId, String activationId,
        String cardId, String boardId, String processId, int processVersion,
        String step, String stepName, int priority) {
      this(occurrence, runId, activationId, cardId, boardId, processId,
          processVersion, step, stepName, priority, 1);
    }

    /** A tarefa aberta com a prioridade padrão. */
    public TaskOpened(Occurrence occurrence, String runId, String activationId,
        String cardId, String boardId, String processId, int processVersion,
        String step, String stepName) {
      this(occurrence, runId, activationId, cardId, boardId, processId,
          processVersion, step, stepName, TaskPriority.DEFAULT.value());
    }

    @Override
    public String type() {
      return "task.opened.v1";
    }
  }

  /**
   * NOTE: {@code interrupting} só existe na exceção acionada: falso quando ela
   * deixa a etapa aberta.
   */
  record TaskDecided(Occurrence occurrence, String runId, String activationId,
      String step, String action, List<String> exits,
      Map<String, Object> values, Optional<String> note,
      Optional<String> exception, Optional<Boolean> interrupting,
      List<String> uncheckedFields)
      implements
        TaskFact {

    public TaskDecided {
      uncheckedFields = List.copyOf(uncheckedFields);
    }

    /** A decisão sem campo concluído sem conferência. */
    public TaskDecided(Occurrence occurrence, String runId,
        String activationId, String step, String action, List<String> exits,
        Map<String, Object> values, Optional<String> note,
        Optional<String> exception, Optional<Boolean> interrupting) {
      this(occurrence, runId, activationId, step, action, exits, values, note,
          exception, interrupting, List.of());
    }

    /** A decisão sem a marca da exceção: a conclusão e a escolha. */
    public TaskDecided(Occurrence occurrence, String runId,
        String activationId, String step, String action, List<String> exits,
        Map<String, Object> values, Optional<String> note,
        Optional<String> exception) {
      this(occurrence, runId, activationId, step, action, exits, values, note,
          exception, Optional.empty());
    }

    @Override
    public String type() {
      return "task.decided.v1";
    }
  }

  record TaskBlocked(Occurrence occurrence, long runVersion)
      implements
        TaskFact {

    @Override
    public String type() {
      return "task.blocked.v1";
    }
  }

  record TaskReleased(Occurrence occurrence, long runVersion)
      implements
        TaskFact {

    @Override
    public String type() {
      return "task.released.v1";
    }
  }

  /**
   * NOTE: {@code message} é o texto da recusa {@code invalid_decision}, que a
   * tarefa mostra à pessoa.
   */
  record TaskReopened(Occurrence occurrence, String state, String reason,
      Optional<String> message)
      implements
        TaskFact {

    @Override
    public String type() {
      return "task.reopened.v1";
    }
  }

  record TaskSuperseded(Occurrence occurrence, String reason,
      Optional<String> successor) implements TaskFact {

    public TaskSuperseded(Occurrence occurrence, String reason) {
      this(occurrence, reason, Optional.empty());
    }

    @Override
    public String type() {
      return "task.superseded.v1";
    }
  }

  /**
   * NOTE: {@code predecessor} é o {@code taskId} da tarefa antiga,
   * {@code candidates}, as chaves dos responsáveis herdados dela, e
   * {@code priority}, a prioridade herdada, de 0 a 10.
   */
  record TaskInherited(Occurrence occurrence, String predecessor,
      List<String> candidates, int priority) implements TaskFact {

    public TaskInherited {
      candidates = List.copyOf(candidates);
    }

    @Override
    public String type() {
      return "task.inherited.v1";
    }
  }

  record TaskClosed(Occurrence occurrence) implements TaskFact {

    @Override
    public String type() {
      return "task.closed.v1";
    }
  }

  /** A pessoa do fato assumiu a tarefa. */
  record TaskClaimed(Occurrence occurrence) implements TaskFact {

    @Override
    public String type() {
      return "task.claimed.v1";
    }
  }

  /** Quem tinha assumido a tarefa a devolveu. */
  record TaskUnclaimed(Occurrence occurrence) implements TaskFact {

    @Override
    public String type() {
      return "task.unclaimed.v1";
    }
  }

  /**
   * NOTE: {@code candidates} são as chaves dos responsáveis novos, e
   * {@code formerCandidates}, as de quem respondia até esta troca.
   */
  record TaskAssigned(Occurrence occurrence, List<String> candidates,
      List<String> formerCandidates) implements TaskFact {

    public static final String ASSIGNED = "task.assigned.v1";

    public TaskAssigned {
      candidates = List.copyOf(candidates);
      formerCandidates = List.copyOf(formerCandidates);
    }

    @Override
    public String type() {
      return ASSIGNED;
    }
  }

  /** NOTE: {@code priority} é a prioridade nova, de 0 a 10. */
  record TaskPrioritized(Occurrence occurrence, int priority)
      implements
        TaskFact {

    @Override
    public String type() {
      return "task.prioritized.v1";
    }
  }

  /** O prazo da tarefa venceu antes da decisão. */
  record TaskExpired(Occurrence occurrence) implements TaskFact {

    @Override
    public String type() {
      return "task.expired.v1";
    }
  }
}
