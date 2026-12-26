package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CollaborationReferences;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Severity;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.model.VersionPartners;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.VersionUses;
import dev.processplatform.process.core.domain.model.WorkspaceConnections;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Receipts;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import io.smallrye.mutiny.Uni;

/**
 * Publica a revisão corrente do rascunho como a versão seguinte, imutável
 * (ADR 0039). Valida antes; o grafo com erro recusa com
 * {@code invalid_graph} e a lista de problemas. A mesma chave de
 * idempotência devolve a versão da primeira vez.
 *
 * <p>
 * NOTE: as conexões que os blocos usam ({@link GraphCheck}) e os parceiros que
 * a colaboração cita são lidos do workspace para a validação e vão para o
 * índice de uso gravado com a versão (ADR 0044 e ADR 0059).
 */
public final class PublishVersion {

  private static final String STALE_DRAFT = "O rascunho mudou desde a última "
      + "leitura. Recarregue e tente de novo.";
  private static final String INVALID_GRAPH = "O grafo tem erros que "
      + "impedem a publicação.";

  public record Command(WorkspaceId workspace, ProcessId process,
      DraftRevisionId expected, IdempotencyKey key, String requestHash) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(requestHash, "requestHash");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final DraftDocuments drafts;
  private final Versions versions;
  private final Receipts receipts;
  private final GraphCheck check;
  private final Clock clock;

  public PublishVersion(Grants grants, Definitions definitions,
      DraftDocuments drafts, Versions versions, Receipts receipts,
      GraphCheck check, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.drafts = Objects.requireNonNull(drafts, "drafts");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.check = Objects.requireNonNull(check, "check");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<VersionSummary> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.PUBLISH))
        .flatMap(granted -> {
          CommandContext context = new CommandContext(granted.person(),
              command.key(), command.requestHash());
          return IdempotentReplay
              .find(receipts, command.workspace(), context).flatMap(
                  receipt -> receipt == null
                      ? publish(command, granted, context)
                      : Uni.createFrom()
                          .item(receipt.result(VersionSummary.class)));
        });
  }

  private Uni<VersionSummary> publish(Command command,
      WorkspaceGrants granted, CommandContext context) {
    return ProcessLookup
        .require(definitions, command.workspace(), command.process())
        .invoke(read -> requireCurrent(read, command))
        .flatMap(read -> Uni.combine().all()
            .unis(drafts.find(command.workspace(), command.process(),
                read.draftRevision().id()), latestOf(command, read))
            .asTuple()
            .flatMap(loaded -> publish(command, granted, context, read,
                loaded.getItem1(), loaded.getItem2())));
  }

  private static void requireCurrent(ProcessSummary read, Command command) {
    if (!read.draftRevision().id().equals(command.expected())) {
      throw ProcessError.preconditionFailed(STALE_DRAFT);
    }
  }

  private Uni<Optional<StoredVersion>> latestOf(Command command,
      ProcessSummary read) {
    int latest = read.definition().latestVersion();
    if (latest == 0) {
      return Uni.createFrom().item(Optional.<StoredVersion>empty());
    }
    return versions.find(command.workspace(), command.process(), latest)
        .map(Optional::ofNullable);
  }

  private Uni<VersionSummary> publish(Command command,
      WorkspaceGrants granted, CommandContext context, ProcessSummary read,
      ProcessDocument document, Optional<StoredVersion> latest) {
    ProcessDefinition.Published published = read.definition().publish(
        read.draftRevision(), document.graph(),
        latest.map(StoredVersion::version), granted.person(),
        clock.instant());
    Graph graph = document.graph();
    VersionUses uses = new VersionUses(check.connectionsOf().apply(graph),
        VersionPartners.of(graph));
    return Uni.combine().all()
        .unis(CalledVersions.of(versions, command.workspace(), graph),
            UsedConnections.of(check.connections(), command.workspace(),
                VersionConnections.withEndPoints(graph, uses.connections())),
            CollaborationReads.of(check.partners(), versions,
                command.workspace(), graph))
        .asTuple()
        .flatMap(loaded -> persist(context, read, published, document,
            new Reads(loaded.getItem1(), loaded.getItem2(),
                loaded.getItem3(), uses)));
  }

  /**
   * O que a validação e a gravação leem antes: as versões chamadas, as
   * conexões e o que a colaboração cita.
   */
  private record Reads(PublishedGraphs called,
      WorkspaceConnections connections, CollaborationReferences references,
      VersionUses uses) {
  }

  private Uni<VersionSummary> persist(CommandContext context,
      ProcessSummary read,
      ProcessDefinition.Published published, ProcessDocument document,
      Reads reads) {
    List<ValidationIssue> issues = check.validator().validate(
        document.graph(), reads.called(), reads.connections(),
        reads.references());
    if (issues.stream().anyMatch(i -> i.severity() == Severity.ERROR)) {
      throw ProcessError.invalidGraph(INVALID_GRAPH, issues);
    }
    return versions.publish(read, published, read.draftRevision().id(),
        reads.uses(), context);
  }
}
