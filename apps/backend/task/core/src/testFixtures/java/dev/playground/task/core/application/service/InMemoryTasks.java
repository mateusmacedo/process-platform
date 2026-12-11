package dev.playground.task.core.application.service;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.Change;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.TaskFact;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Segue o contrato da porta: a mudança nunca chega vazia, a criação recusa a
 * tarefa que já existe e a gravação confere a revisão, as duas com
 * {@code conflict}. Guarda os fatos na ordem das gravações.
 */
public class InMemoryTasks implements Tasks {

  private static final Comparator<HumanTask> LISTED_ORDER = Comparator
      .comparing((HumanTask task) -> task.state().value())
      .thenComparing(HumanTask::openedAt)
      .thenComparing(task -> task.id().value());

  private final Map<WorkspaceId, Map<TaskId, HumanTask>> stored = new LinkedHashMap<>();
  private final List<TaskFact> facts = new ArrayList<>();
  private final List<CommandContext> contexts = new ArrayList<>();
  private Runnable interference = () -> {
  };
  private int writes;

  public void put(WorkspaceId workspace, HumanTask task) {
    of(workspace).put(task.id(), task);
  }

  public HumanTask get(WorkspaceId workspace, TaskId id) {
    return of(workspace).get(id);
  }

  /**
   * Esquece as tarefas, os fatos, as gravações e a interferência, para
   * começar do zero.
   */
  public void clear() {
    stored.clear();
    facts.clear();
    contexts.clear();
    writes = 0;
    interference = () -> {
    };
  }

  /** Outro pedido que grava logo antes de cada gravação. */
  public void interfere(Runnable change) {
    interference = change;
  }

  public List<TaskFact> facts() {
    return List.copyOf(facts);
  }

  public List<CommandContext> contexts() {
    return List.copyOf(contexts);
  }

  public int writes() {
    return writes;
  }

  @Override
  public Uni<HumanTask> find(WorkspaceId workspace, TaskId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  @Override
  public Uni<List<HumanTask>> ofRun(WorkspaceId workspace, RunId run) {
    return Uni.createFrom().item(() -> {
      List<HumanTask> found = new ArrayList<>();
      for (HumanTask task : of(workspace).values()) {
        if (task.run().equals(run)) {
          found.add(task);
        }
      }
      return found;
    });
  }

  @Override
  public Uni<HumanTask> create(WorkspaceId workspace,
      Change<HumanTask> creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      begin(creation);
      if (of(workspace).containsKey(creation.state().id())) {
        throw TaskError.conflict("A tarefa já existe");
      }
      return commit(workspace, creation, context);
    });
  }

  @Override
  public Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      begin(change);
      HumanTask current = of(workspace).get(change.state().id());
      if (current == null
          || !current.revision().equals(change.state().revision())) {
        throw TaskError.conflict("A tarefa mudou desde a leitura");
      }
      return commit(workspace, change, context);
    });
  }

  /**
   * Lista na ordem do índice (estado, abertura e id); o cursor é o id da
   * última tarefa da página.
   */
  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<HumanTask> listed = new ArrayList<>();
      for (HumanTask task : of(workspace).values()) {
        if (matches(task, listing)) {
          listed.add(task);
        }
      }
      listed.sort(LISTED_ORDER);
      int first = firstAfter(listed, listing.cursor());
      int end = Math.min(first + listing.limit(), listed.size());
      String next = null;
      if (end < listed.size()) {
        next = listed.get(end - 1).id().value();
      }
      return new Results(listed.subList(first, end), next);
    });
  }

  private static boolean matches(HumanTask task, Listing listing) {
    return listing.state().map(state -> state == task.state()).orElse(true)
        && listing.board().map(board -> board.equals(task.board()))
            .orElse(true);
  }

  private static int firstAfter(List<HumanTask> listed, String cursor) {
    if (cursor == null) {
      return 0;
    }
    for (int position = 0; position < listed.size(); position++) {
      if (listed.get(position).id().value().equals(cursor)) {
        return position + 1;
      }
    }
    throw TaskError.invalidInput("O cursor da página é inválido.");
  }

  private void begin(Change<HumanTask> change) {
    if (change.isEmpty()) {
      throw new IllegalStateException("a mudança chegou vazia à porta");
    }
    writes++;
    interference.run();
  }

  private HumanTask commit(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context) {
    HumanTask saved = revised(change.state());
    put(workspace, saved);
    facts.addAll(change.facts());
    contexts.add(context);
    return saved;
  }

  private static HumanTask revised(HumanTask task) {
    return new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), task.state(),
        task.runPause(), task.decided(), task.openedAt(),
        task.revision().next(), task.rejection());
  }

  private Map<TaskId, HumanTask> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
