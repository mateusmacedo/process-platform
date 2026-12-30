package dev.processplatform.process.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As definições de processo do workspace, com o ponteiro do rascunho e o
 * histórico de revisões (ADR 0039).
 *
 * <p>
 * NOTE: toda escrita é condicional e grava, na mesma transação, o recibo da
 * chave; a recusa do recibo falha com {@code conflict} (menos em
 * {@code duplicate}, que emite a cópia de quem gravou antes). {@code create} e {@code duplicate}
 * gravam a definição, a reserva do nome e a primeira revisão; {@code save}
 * confere a revisão da definição lida ({@code precondition_failed} se mudou)
 * e, quando o nome muda, troca a reserva ({@code name_taken} se outro o
 * tomou); {@code saveDraft} só move o ponteiro se a revisão corrente ainda for
 * a lida. As leituras de uma definição são fortes; {@code find} emite
 * {@code null} quando ela não existe.
 */
public interface Definitions {

  Uni<ProcessSummary> find(WorkspaceId workspace, ProcessId id);

  Uni<Page<ProcessSummary>> list(WorkspaceId workspace, boolean archived,
      String cursor);

  Uni<ProcessNames> names(WorkspaceId workspace);

  /** As revisões do rascunho, da mais nova para a mais antiga. */
  Uni<List<DraftRevision>> revisions(WorkspaceId workspace, ProcessId id);

  /**
   * Uma página das revisões, da mais nova para a mais antiga; o cursor é o da
   * página anterior, e o que não for dele recusa com {@code invalid_input}.
   */
  Uni<Page<DraftRevision>> revisions(WorkspaceId workspace, ProcessId id,
      int limit, String cursor);

  /** Emite {@code null} quando a revisão não existe. */
  Uni<DraftRevision> revision(WorkspaceId workspace, ProcessId id,
      long number);

  Uni<ProcessSummary> create(ProcessSummary created, CommandContext context);

  Uni<ProcessSummary> save(ProcessSummary read, ProcessDefinition changed,
      Instant at, CommandContext context);

  Uni<ProcessSummary> saveDraft(ProcessSummary read,
      ProcessDefinition.DraftSaved saved, CommandContext context);

  /**
   * Grava a cópia junto do recibo da chave; emite a cópia da primeira
   * execução quando outro pedido igual gravou antes.
   */
  Uni<ProcessSummary> duplicate(ProcessSummary copy, CommandContext context);
}
