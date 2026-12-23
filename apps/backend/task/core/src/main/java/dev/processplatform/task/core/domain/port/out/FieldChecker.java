package dev.processplatform.task.core.domain.port.out;

import java.util.Objects;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.model.PendingCheck;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Quem pergunta à API do desenho se o valor de um campo serve (ADR 0054).
 *
 * <p>
 * INVARIANT: a falha que não é o limite de conferências vem como
 * {@link FieldVerdict#UNAVAILABLE}; o limite vem como
 * {@code too_many_checks}, e nunca como sem resposta.
 */
public interface FieldChecker {

  Uni<FieldVerdict> check(Request request);

  /** Ao preencher o campo ou ao decidir a tarefa. */
  enum Purpose {
    TYPING("typing"),
    DECIDING("deciding");

    private final String value;

    Purpose(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  record Request(WorkspaceId workspace, TaskId task, PendingCheck field,
      PersonId person, Purpose purpose) {

    public Request {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(field, "field");
      Objects.requireNonNull(person, "person");
      Objects.requireNonNull(purpose, "purpose");
    }
  }
}
