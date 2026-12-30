package dev.processplatform.task.core.domain.port.out;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.List;
import java.util.Objects;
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

  /**
   * Os vereditos de um lote, na ordem dos campos, quando a decisão confere
   * células de um grupo. O limite estourado recusa o lote inteiro.
   */
  default Uni<List<FieldVerdict>> checkAll(Batch batch) {
    return Uni.join()
        .all(batch.fields().stream()
            .map(field -> check(new Request(batch.workspace(), batch.task(),
                field, batch.person(), Purpose.DECIDING)))
            .toList())
        .andFailFast();
  }

  /**
   * NOTE: {@code fields} traz um campo por valor distinto, e {@code cells},
   * quantos campos e células esperam esses vereditos.
   */
  record Batch(WorkspaceId workspace, TaskId task, List<PendingCheck> fields,
      int cells, PersonId person) {

    public Batch {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      fields = List.copyOf(fields);
      Objects.requireNonNull(person, "person");
    }
  }
}
