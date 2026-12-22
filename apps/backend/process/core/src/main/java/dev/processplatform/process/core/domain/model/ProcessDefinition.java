package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * Uma definição de processo de um workspace: nome único (sem diferenciar
 * maiúsculas, contando os arquivados), descrição, arquivamento, a revisão
 * corrente do rascunho e o número da última versão publicada, com as regras do
 * catálogo do painel ({@code catalog-changes.ts} e {@code catalog-names.ts}).
 *
 * <p>
 * NOTE: {@code description} falta ({@code null}) quando vazia;
 * {@code draftRevision} é zero antes do primeiro rascunho, e
 * {@code latestVersion}, antes da primeira publicação. {@code revision} é a
 * revisão gravada da definição, para o {@code If-Match}. Os nomes do
 * workspace chegam em {@link ProcessNames}, lidos pelo caso de uso.
 */
public record ProcessDefinition(ProcessId id, WorkspaceId workspace,
    String name, String description, boolean archived, long draftRevision,
    int latestVersion, Revision revision) {

  /** A definição com a revisão nova do rascunho. */
  public record DraftSaved(ProcessDefinition definition,
      DraftRevision revision) {
  }

  /** A definição com a versão nova e a versão publicada. */
  public record Published(ProcessDefinition definition,
      ProcessVersion version) {
  }

  private static final String STALE_DRAFT = "O rascunho mudou desde a última "
      + "leitura. Recarregue e tente de novo.";

  public ProcessDefinition {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(revision, "revision");
    if (Names.isBlank(name)) {
      throw ProcessError.invalidInput("Informe o nome do processo.");
    }
    name = Names.trim(name);
    description = tidy(description);
    if (draftRevision < 0 || latestVersion < 0) {
      throw new IllegalArgumentException(
          "revisão do rascunho e versão não podem ser negativas");
    }
  }

  /** O nome sem espaços nas pontas e sem diferença de maiúsculas. */
  public String nameKey() {
    return Names.key(name);
  }

  /** Processo novo, sem rascunho e sem versão publicada. */
  public static ProcessDefinition create(ProcessId id, WorkspaceId workspace,
      String name, String description, ProcessNames names) {
    names.requireAvailable(name, null);
    return new ProcessDefinition(id, workspace, name, description, false, 0, 0,
        Revision.unsaved());
  }

  public ProcessDefinition rename(String newName, ProcessNames names) {
    names.requireAvailable(newName, id);
    if (Names.trim(newName).equals(name)) {
      return this;
    }
    return new ProcessDefinition(id, workspace, newName, description,
        archived, draftRevision, latestVersion, revision);
  }

  /** Descrição nova; vazia, o processo fica sem descrição. */
  public ProcessDefinition describe(String newDescription) {
    return new ProcessDefinition(id, workspace, name, newDescription,
        archived, draftRevision, latestVersion, revision);
  }

  public ProcessDefinition archive() {
    return withArchived(true);
  }

  public ProcessDefinition restore() {
    return withArchived(false);
  }

  /**
   * A cópia, com o nome {@code (cópia N)} livre no workspace, a mesma
   * descrição e nenhuma versão; o rascunho dela é gravado à parte, a partir do
   * rascunho deste processo ou, sem ele, da última versão.
   */
  public ProcessDefinition duplicate(ProcessId copyId, ProcessNames names) {
    return new ProcessDefinition(copyId, workspace, names.copyNameOf(name),
        description, false, 0, 0, Revision.unsaved());
  }

  /** Recusa com {@code precondition_failed} a mudança sobre revisão velha. */
  public void requireRevision(Revision expected) {
    revision.requireMatches(expected);
  }

  /**
   * Grava o grafo como a revisão seguinte do rascunho. {@code expected} é a
   * revisão que quem grava leu (o {@code If-Match}); outra recusa com
   * {@code precondition_failed}.
   */
  public DraftSaved saveDraft(long expected, DraftRevisionId revisionId,
      Graph graph, PersonId author, Instant at) {
    if (expected != draftRevision) {
      throw ProcessError.preconditionFailed(STALE_DRAFT);
    }
    DraftRevision saved = new DraftRevision(revisionId, draftRevision + 1,
        author, at, GraphHash.of(graph));
    ProcessDefinition changed = new ProcessDefinition(id, workspace, name,
        description, archived, saved.number(), latestVersion, revision);
    return new DraftSaved(changed, saved);
  }

  /**
   * Publica a revisão corrente do rascunho ({@code graph} é o grafo dela)
   * como a versão seguinte; {@code latest} é a última versão, vazia antes da
   * primeira.
   *
   * <p>
   * NOTE: revisão já publicada recusa com {@code revision_already_published},
   * e revisão velha com {@code precondition_failed}; validar o grafo antes é
   * papel de quem publica.
   */
  public Published publish(DraftRevision draft, Graph graph,
      Optional<ProcessVersion> latest, PersonId author, Instant at) {
    if (draft.number() != draftRevision) {
      throw ProcessError.preconditionFailed(STALE_DRAFT);
    }
    requireSameGraph(draft, graph);
    requireLatest(latest);
    boolean alreadyPublished = latest
        .map(version -> version.sourceRevision() == draft.number())
        .orElse(false);
    if (alreadyPublished) {
      throw ProcessError.revisionAlreadyPublished(
          "Não há alterações desde a versão " + latestVersion + ".");
    }
    int number = latestVersion + 1;
    ProcessVersion version = ProcessVersion.publish(number, graph,
        draft.number(), author, at);
    ProcessDefinition changed = new ProcessDefinition(id, workspace, name,
        description, archived, draftRevision, number, revision);
    return new Published(changed, version);
  }

  private ProcessDefinition withArchived(boolean value) {
    if (archived == value) {
      return this;
    }
    return new ProcessDefinition(id, workspace, name, description, value,
        draftRevision, latestVersion, revision);
  }

  private static void requireSameGraph(DraftRevision draft, Graph graph) {
    if (!GraphHash.of(graph).equals(draft.graphHash())) {
      throw new IllegalArgumentException(
          "o grafo não é o da revisão " + draft.number() + " do rascunho");
    }
  }

  private void requireLatest(Optional<ProcessVersion> latest) {
    int given = latest.map(ProcessVersion::number).orElse(0);
    if (given != latestVersion) {
      throw new IllegalArgumentException("a última versão é a "
          + latestVersion + ", e não a " + given);
    }
  }

  private static String tidy(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = Names.trim(text);
    return trimmed.isEmpty() ? null : trimmed;
  }
}
