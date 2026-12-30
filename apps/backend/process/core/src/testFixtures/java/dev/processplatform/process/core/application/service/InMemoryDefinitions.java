package dev.processplatform.process.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import io.smallrye.mutiny.Uni;

/**
 * As definições em memória, com as mesmas recusas do adaptador: nome único,
 * revisão da definição e ponteiro do rascunho conferidos na gravação.
 */
public class InMemoryDefinitions implements Definitions {

  private static final int PAGE_SIZE = 2;

  private final Map<String, ProcessSummary> processes = new HashMap<>();
  private final Map<String, List<DraftRevision>> revisions = new HashMap<>();
  private final InMemoryReceipts receipts;

  public InMemoryDefinitions(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  public void clear() {
    processes.clear();
    revisions.clear();
  }

  public void put(ProcessSummary summary) {
    processes.put(key(summary.workspace(), summary.id()), summary);
    revisions.computeIfAbsent(key(summary.workspace(), summary.id()),
        key -> new ArrayList<>()).add(summary.draftRevision());
  }

  public ProcessSummary get(WorkspaceId workspace, ProcessId id) {
    return processes.get(key(workspace, id));
  }

  @Override
  public Uni<ProcessSummary> find(WorkspaceId workspace, ProcessId id) {
    return Uni.createFrom().item(() -> get(workspace, id));
  }

  @Override
  public Uni<Page<ProcessSummary>> list(WorkspaceId workspace,
      boolean archived, String cursor) {
    return Uni.createFrom().item(() -> page(workspace, archived, cursor));
  }

  @Override
  public Uni<ProcessNames> names(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> new ProcessNames(
        inWorkspace(workspace).stream().map(summary -> new ProcessNames.Taken(
            summary.id(), summary.definition().name(),
            summary.definition().archived())).toList()));
  }

  @Override
  public Uni<List<DraftRevision>> revisions(WorkspaceId workspace,
      ProcessId id) {
    return Uni.createFrom().item(() -> {
      List<DraftRevision> all = new ArrayList<>(
          revisions.getOrDefault(key(workspace, id), List.of()));
      all.sort(Comparator.comparingLong(DraftRevision::number).reversed());
      return all;
    });
  }

  public Uni<Page<DraftRevision>> revisions(WorkspaceId workspace,
      ProcessId id, int limit, String cursor) {
    return revisions(workspace, id).map(all -> {
      int from = cursor == null ? 0 : Integer.parseInt(cursor);
      int to = Math.min(all.size(), from + limit);
      return new Page<>(all.subList(from, to),
          to < all.size() ? Integer.toString(to) : null);
    });
  }

  public Uni<DraftRevision> revision(WorkspaceId workspace, ProcessId id,
      long number) {
    return revisions(workspace, id).map(all -> all.stream()
        .filter(revision -> revision.number() == number).findFirst()
        .orElse(null));
  }

  public Uni<ProcessSummary> create(ProcessSummary created) {
    return Uni.createFrom().item(() -> store(created));
  }

  public Uni<ProcessSummary> save(ProcessSummary read,
      ProcessDefinition changed, Instant at) {
    return Uni.createFrom().item(() -> {
      ProcessSummary stored = get(read.workspace(), read.id());
      read.definition().requireRevision(stored.definition().revision());
      requireFreeName(changed, read.id());
      ProcessDefinition next = withRevision(changed,
          stored.definition().revision().next());
      return replace(new ProcessSummary(next, stored.draftRevision(), at));
    });
  }

  public Uni<ProcessSummary> saveDraft(ProcessSummary read,
      ProcessDefinition.DraftSaved saved) {
    return Uni.createFrom().item(() -> {
      ProcessSummary stored = get(read.workspace(), read.id());
      if (!stored.draftRevision().id().equals(read.draftRevision().id())) {
        throw ProcessError.preconditionFailed("rascunho mudou");
      }
      revisions.get(key(read.workspace(), read.id()))
          .add(saved.revision());
      return replace(new ProcessSummary(
          withRevision(saved.definition(), stored.definition().revision()),
          saved.revision(), saved.revision().savedAt()));
    });
  }

  @Override
  public Uni<ProcessSummary> duplicate(ProcessSummary copy,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      ProcessSummary stored = store(copy);
      receipts.store(copy.workspace(), context, stored);
      return stored;
    });
  }

  /**
   * NOTE: as gravações com recibo ficam sem {@code @Override} até a porta as
   * declarar, para os fixtures compilarem antes e depois.
   */
  @Override
  public Uni<ProcessSummary> create(ProcessSummary created,
      CommandContext context) {
    return create(created).invoke(
        stored -> receipts.store(stored.workspace(), context, stored));
  }

  @Override
  public Uni<ProcessSummary> save(ProcessSummary read,
      ProcessDefinition changed, Instant at, CommandContext context) {
    return save(read, changed, at).invoke(
        stored -> receipts.store(stored.workspace(), context, stored));
  }

  @Override
  public Uni<ProcessSummary> saveDraft(ProcessSummary read,
      ProcessDefinition.DraftSaved saved, CommandContext context) {
    return saveDraft(read, saved).invoke(
        stored -> receipts.store(stored.workspace(), context, stored));
  }

  private ProcessSummary store(ProcessSummary created) {
    requireFreeName(created.definition(), created.id());
    ProcessDefinition first = withRevision(created.definition(),
        created.definition().revision().next());
    ProcessSummary stored = new ProcessSummary(first,
        created.draftRevision(), created.updatedAt());
    processes.put(key(stored.workspace(), stored.id()), stored);
    revisions.computeIfAbsent(key(stored.workspace(), stored.id()),
        key -> new ArrayList<>()).add(stored.draftRevision());
    return stored;
  }

  private ProcessSummary replace(ProcessSummary next) {
    processes.put(key(next.workspace(), next.id()), next);
    return next;
  }

  public ProcessSummary withLatestVersion(ProcessSummary read, int latest) {
    ProcessDefinition d = read.definition();
    return replace(new ProcessSummary(new ProcessDefinition(d.id(),
        d.workspace(), d.name(), d.description(), d.archived(),
        d.draftRevision(), latest, d.revision()), read.draftRevision(),
        read.updatedAt()));
  }

  private void requireFreeName(ProcessDefinition definition, ProcessId self) {
    boolean taken = inWorkspace(definition.workspace()).stream()
        .anyMatch(other -> !other.id().equals(self) && other.definition()
            .nameKey().equals(definition.nameKey()));
    if (taken) {
      throw ProcessError.nameTaken("Já existe um processo com este nome.");
    }
  }

  private Page<ProcessSummary> page(WorkspaceId workspace, boolean archived,
      String cursor) {
    List<ProcessSummary> all = inWorkspace(workspace).stream()
        .filter(summary -> summary.definition().archived() == archived)
        .sorted(Comparator.comparing(
            (ProcessSummary summary) -> summary.definition().nameKey()))
        .toList();
    int from = cursor == null ? 0 : Integer.parseInt(cursor);
    int to = Math.min(all.size(), from + PAGE_SIZE);
    return new Page<>(all.subList(from, to),
        to < all.size() ? Integer.toString(to) : null);
  }

  private List<ProcessSummary> inWorkspace(WorkspaceId workspace) {
    return processes.values().stream()
        .filter(summary -> summary.workspace().equals(workspace)).toList();
  }

  private static ProcessDefinition withRevision(ProcessDefinition d,
      dev.processplatform.process.core.domain.model.Revision revision) {
    return new ProcessDefinition(d.id(), d.workspace(), d.name(),
        d.description(), d.archived(), d.draftRevision(), d.latestVersion(),
        revision);
  }

  private static String key(WorkspaceId workspace, ProcessId id) {
    return workspace.value() + "/" + id.value();
  }
}
