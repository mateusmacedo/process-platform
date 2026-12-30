package dev.processplatform.board.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: a gravação confere a revisão lida, e a remoção
 * também. Cada gravação passa pelo {@link WriteRecorder}, como o recibo e os
 * fatos da transação do adaptador.
 */
public class InMemoryAutomations implements Automations {

  private final Map<WorkspaceId, Map<AutomationId, Automation>> stored = new LinkedHashMap<>();
  private final Map<WorkspaceId, Map<AutomationId, ScheduledAutomation>> schedules = new LinkedHashMap<>();
  private final WriteRecorder recorder;
  private Predicate<WorkspaceId> closed = workspace -> false;

  public InMemoryAutomations(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    stored.clear();
    schedules.clear();
    closed = workspace -> false;
  }

  /**
   * NOTE: espelha a condição da marca na transação do DynamoDB, que vale para
   * criar e alterar; {@code saveForShutdown} passa.
   */
  public void refuseWritesWhen(Predicate<WorkspaceId> deleted) {
    closed = deleted;
  }

  public void put(WorkspaceId workspace, Automation automation) {
    of(workspace).put(automation.id(), automation);
    indexSchedule(workspace, automation);
  }

  public Automation get(WorkspaceId workspace, AutomationId id) {
    return of(workspace).get(id);
  }

  public boolean has(WorkspaceId workspace, AutomationId id) {
    return of(workspace).containsKey(id);
  }

  @Override
  public Uni<List<Automation>> of(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> {
      List<Automation> found = new ArrayList<>();
      for (Automation automation : of(workspace).values()) {
        if (automation.board().equals(board)) {
          found.add(automation);
        }
      }
      return found;
    });
  }

  @Override
  public Uni<Automation> find(WorkspaceId workspace, BoardId board,
      AutomationId id) {
    return Uni.createFrom().item(() -> {
      Automation automation = get(workspace, id);
      if (automation == null || !automation.board().equals(board)) {
        return null;
      }
      return automation;
    });
  }

  @Override
  public Uni<Automation> create(WorkspaceId workspace,
      Change<Automation> creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      requireOpen(workspace);
      Automation saved = revised(creation.state(), 1);
      put(workspace, saved);
      recorder.commit(workspace, context, WriteRecorder.Effect.CREATED, saved,
          creation.facts());
      return saved;
    });
  }

  @Override
  public Uni<Automation> save(WorkspaceId workspace, Change<Automation> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Automation current = requireUnchanged(workspace, change.state());
      requireOpen(workspace);
      return changed(workspace, current, change, context);
    });
  }

  @Override
  public Uni<Automation> saveForShutdown(WorkspaceId workspace,
      Change<Automation> change, CommandContext context) {
    return Uni.createFrom().item(() -> changed(workspace,
        requireUnchanged(workspace, change.state()), change, context));
  }

  private Automation changed(WorkspaceId workspace, Automation current,
      Change<Automation> change, CommandContext context) {
    Automation saved = revised(change.state(),
        current.revision().value() + 1);
    put(workspace, saved);
    recorder.commit(workspace, context, WriteRecorder.Effect.CHANGED, saved,
        change.facts());
    return saved;
  }

  private void requireOpen(WorkspaceId workspace) {
    if (closed.test(workspace)) {
      throw BoardError.workspaceDeleted();
    }
  }

  @Override
  public Uni<List<ScheduledAutomation>> dueSchedules(Instant now, int limit) {
    return Uni.createFrom().item(() -> schedules.values().stream()
        .flatMap(byId -> byId.values().stream())
        .filter(due -> !due.nextFireAt().isAfter(now))
        .sorted(Comparator.comparing(ScheduledAutomation::nextFireAt))
        .limit(limit).toList());
  }

  @Override
  public Uni<Boolean> advanceSchedule(ScheduledAutomation due,
      Instant nextFireAt) {
    return Uni.createFrom().item(() -> {
      Map<AutomationId, ScheduledAutomation> byId = schedulesOf(
          due.workspace());
      ScheduledAutomation current = byId.get(due.id());
      if (current == null || !current.nextFireAt().equals(due.nextFireAt())) {
        return false;
      }
      byId.put(due.id(), new ScheduledAutomation(due.workspace(), due.board(),
          due.id(), nextFireAt));
      return true;
    });
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Automation> removal,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      Automation current = requireUnchanged(workspace, removal.state());
      of(workspace).remove(current.id());
      schedulesOf(workspace).remove(current.id());
      recorder.commit(workspace, context, WriteRecorder.Effect.DELETED,
          current, removal.facts());
      return null;
    });
  }

  private Map<AutomationId, Automation> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }

  private Map<AutomationId, ScheduledAutomation> schedulesOf(
      WorkspaceId workspace) {
    return schedules.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }

  /** Espelha o índice esparso: só a agenda ligada tem próximo disparo. */
  private void indexSchedule(WorkspaceId workspace, Automation automation) {
    Map<AutomationId, ScheduledAutomation> byId = schedulesOf(workspace);
    if (!automation.definition().enabled()
        || !(automation.definition()
            .trigger() instanceof AutomationTrigger.Schedule schedule)) {
      byId.remove(automation.id());
      return;
    }
    byId.put(automation.id(), new ScheduledAutomation(workspace,
        automation.board(), automation.id(), schedule.nextFireAfter(
            automation.createdAt(), automation.updatedAt())));
  }

  private Automation requireUnchanged(WorkspaceId workspace,
      Automation automation) {
    Automation current = get(workspace, automation.id());
    if (current == null) {
      throw new IllegalStateException("automação inexistente no fake");
    }
    current.revision().requireMatches(automation.revision(), "A automação");
    return current;
  }

  private static Automation revised(Automation automation, long value) {
    return new Automation(automation.id(), automation.board(),
        automation.workspace(), automation.scope(), automation.definition(),
        automation.createdAt(), automation.createdBy(), automation.updatedAt(),
        automation.updatedBy(), new Revision(value));
  }
}
