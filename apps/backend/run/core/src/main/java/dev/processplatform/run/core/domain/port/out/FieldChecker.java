package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.List;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.PendingCheck;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Quem pergunta à API do desenho se os valores servem (ADR 0054).
 *
 * <p>
 * INVARIANT: a falha que não é o limite de conferências vem como
 * {@link FieldVerdict#UNAVAILABLE}; o limite vem como
 * {@code too_many_checks}, e nunca como sem resposta.
 */
public interface FieldChecker {

  /** Os vereditos de um lote, na ordem dos valores. */
  Uni<List<FieldVerdict>> checkAll(Batch batch);

  /**
   * NOTE: {@code values} traz um campo por valor distinto, e {@code cells},
   * quantos campos e células esperam esses vereditos.
   */
  record Batch(WorkspaceId workspace, RunId run, List<PendingCheck> values,
      int cells, PersonId person) {

    public Batch {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      values = List.copyOf(values);
      Objects.requireNonNull(person, "person");
    }
  }
}
