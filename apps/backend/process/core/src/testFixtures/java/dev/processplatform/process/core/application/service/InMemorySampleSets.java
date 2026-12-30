package dev.processplatform.process.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/**
 * Os conjuntos de exemplo em memória, com as mesmas recusas do adaptador: nome
 * único no processo, máximo por processo e revisão lida. Não há vencimento.
 */
public class InMemorySampleSets implements SampleSets {

  private final Map<SampleSetId, StoredSampleSet> sets = new HashMap<>();
  private InMemoryReceipts receipts;

  public void recordIn(InMemoryReceipts recorded) {
    receipts = recorded;
  }

  public void clear() {
    sets.clear();
  }

  @Override
  public Uni<List<SampleSet>> list(WorkspaceId workspace, ProcessId process) {
    return Uni.createFrom().item(() -> of(workspace, process));
  }

  @Override
  public Uni<StoredSampleSet> find(WorkspaceId workspace, ProcessId process,
      SampleSetId id) {
    return Uni.createFrom().item(() -> {
      StoredSampleSet found = sets.get(id);
      return found != null && belongs(found.set(), workspace, process)
          ? found
          : null;
    });
  }

  @Override
  public Uni<Void> add(StoredSampleSet added, CommandContext context) {
    return Uni.createFrom().voidItem().invoke(() -> {
      SampleSet set = added.set();
      if (of(set.workspace(), set.process())
          .size() >= SampleSet.MAX_PER_PROCESS) {
        throw ProcessError.sampleSetLimitReached("limite de conjuntos");
      }
      requireFreeName(set);
      sets.put(set.id(), added);
      keepReceipt(set.workspace(), context, set);
    });
  }

  @Override
  public Uni<Void> replace(SampleSet read, StoredSampleSet changed,
      CommandContext context) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireRead(read);
      requireFreeName(changed.set());
      sets.put(read.id(), changed);
      keepReceipt(read.workspace(), context, changed.set());
    });
  }

  @Override
  public Uni<Void> remove(SampleSet read, CommandContext context) {
    return Uni.createFrom().voidItem().invoke(() -> {
      requireRead(read);
      sets.remove(read.id());
      keepReceipt(read.workspace(), context, Boolean.TRUE);
    });
  }

  private List<SampleSet> of(WorkspaceId workspace, ProcessId process) {
    return sets.values().stream().map(StoredSampleSet::set)
        .filter(set -> belongs(set, workspace, process)).toList();
  }

  private static boolean belongs(SampleSet set, WorkspaceId workspace,
      ProcessId process) {
    return set.workspace().equals(workspace) && set.process().equals(process);
  }

  private void requireFreeName(SampleSet wanted) {
    boolean taken = of(wanted.workspace(), wanted.process()).stream()
        .anyMatch(other -> !other.id().equals(wanted.id())
            && other.nameKey().equals(wanted.nameKey()));
    if (taken) {
      throw ProcessError.sampleSetNameTaken("nome repetido");
    }
  }

  private void requireRead(SampleSet read) {
    StoredSampleSet stored = sets.get(read.id());
    if (stored == null || stored.set().revision() != read.revision()) {
      throw ProcessError.preconditionFailed("o conjunto mudou");
    }
  }

  private void keepReceipt(WorkspaceId workspace, CommandContext context,
      Object result) {
    if (receipts != null) {
      receipts.store(workspace, context, result);
    }
  }
}
