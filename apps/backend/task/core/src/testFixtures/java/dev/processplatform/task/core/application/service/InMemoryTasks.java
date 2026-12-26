package dev.processplatform.task.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: a mudança nunca chega vazia, a criação recusa a
 * tarefa que já existe e o controle da execução que mudou desde a leitura, e
 * as gravações da tarefa e do registro da execução conferem a revisão, todas
 * com {@code conflict}. Guarda os fatos na ordem das gravações e conta à
 * parte as gravações do registro da execução.
 */
public class InMemoryTasks implements Tasks {

  private static final Comparator<HumanTask> LISTED_ORDER = Comparator
      .comparing((HumanTask task) -> task.state().value())
      .thenComparing(HumanTask::openedAt)
      .thenComparing(task -> task.id().value());

  private final Map<WorkspaceId, Map<TaskId, HumanTask>> stored = new LinkedHashMap<>();
  private final Map<WorkspaceId, Map<TaskId, ProcessData>> dataSeen = new LinkedHashMap<>();
  private final List<TaskFact> facts = new ArrayList<>();
  private final List<CommandContext> contexts = new ArrayList<>();
  private final List<WriteDispute> disputes = new ArrayList<>();
  private final Map<WorkspaceId, Map<RunId, RunStatus>> statuses = new LinkedHashMap<>();
  private Runnable interference = () -> {
  };
  private int writes;
  private int statusWrites;

  public void put(WorkspaceId workspace, HumanTask task) {
    of(workspace).put(task.id(), task);
  }

  public void putProcessData(WorkspaceId workspace, TaskId id,
      ProcessData data) {
    dataOf(workspace).put(id, data);
  }

  public HumanTask get(WorkspaceId workspace, TaskId id) {
    return of(workspace).get(id);
  }

  public void putRunStatus(WorkspaceId workspace, RunStatus status) {
    statusesOf(workspace).put(status.run(), status);
  }

  public RunStatus runStatusOf(WorkspaceId workspace, RunId run) {
    return statusesOf(workspace).getOrDefault(run, RunStatus.unknown(run));
  }

  /**
   * Esquece as tarefas, os fatos, as gravações e a interferência, para
   * começar do zero.
   */
  public void clear() {
    stored.clear();
    dataSeen.clear();
    facts.clear();
    contexts.clear();
    disputes.clear();
    statuses.clear();
    writes = 0;
    statusWrites = 0;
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

  /** As disputas de gravação que os comandos contaram, na ordem. */
  public List<WriteDispute> disputes() {
    return List.copyOf(disputes);
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.add(dispute);
  }

  public int writes() {
    return writes;
  }

  public int statusWrites() {
    return statusWrites;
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
  public Uni<RunStatus> runStatus(WorkspaceId workspace, RunId run) {
    return Uni.createFrom().item(() -> runStatusOf(workspace, run));
  }

  @Override
  public Uni<RunStatus> saveRunStatus(WorkspaceId workspace, RunStatus status,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      statusWrites++;
      requireUnchanged(workspace, status);
      RunStatus saved = new RunStatus(status.run(), status.pause(),
          status.closed(), status.closedVersion(), status.revision().next(),
          status.predecessor(), status.migratedTo());
      putRunStatus(workspace, saved);
      return saved;
    });
  }

  @Override
  public Uni<HumanTask> create(WorkspaceId workspace,
      Change<HumanTask> creation, ProcessData data, RunStatus runSeen,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      begin(creation);
      if (of(workspace).containsKey(creation.state().id())) {
        throw TaskError.conflict("A tarefa já existe");
      }
      requireUnchanged(workspace, runSeen);
      putProcessData(workspace, creation.state().id(), data);
      return commit(workspace, creation, context);
    });
  }

  @Override
  public Uni<ProcessData> processData(WorkspaceId workspace, TaskId id) {
    return Uni.createFrom().item(
        () -> dataOf(workspace).getOrDefault(id, ProcessData.NONE));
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

  /**
   * Junta as tarefas das chaves de responsável na ordem do índice, cada uma
   * uma vez só; o cursor guarda, por chave, a ordem da última tarefa dela já
   * entregue, e a chave fora do cursor começa do início.
   */
  @Override
  public Uni<Results> assigned(WorkspaceId workspace,
      AssigneeListing listing) {
    return Uni.createFrom().item(() -> {
      Set<String> keys = new HashSet<>();
      for (TaskAssignee assignee : listing.assignees()) {
        keys.add(assignee.key());
      }
      Map<String, String> next = new TreeMap<>(positionsOf(listing.cursor()));
      next.keySet().retainAll(keys);
      TreeMap<String, HumanTask> pending = pendingOf(workspace, listing, keys,
          Map.copyOf(next));
      List<HumanTask> page = new ArrayList<>();
      for (Map.Entry<String, HumanTask> entry : pending.entrySet()) {
        if (page.size() == listing.limit()) {
          break;
        }
        page.add(entry.getValue());
        for (String key : entry.getValue().candidates().keys()) {
          if (keys.contains(key)) {
            next.put(key, entry.getKey());
          }
        }
      }
      String cursor = null;
      if (pending.size() > page.size()) {
        cursor = cursorOf(next);
      }
      return new Results(page, cursor);
    });
  }

  /** As tarefas que alguma das chaves ainda não entregou, pela ordem delas. */
  private TreeMap<String, HumanTask> pendingOf(WorkspaceId workspace,
      AssigneeListing listing, Set<String> keys,
      Map<String, String> positions) {
    TreeMap<String, HumanTask> pending = new TreeMap<>();
    for (HumanTask task : of(workspace).values()) {
      boolean inState = listing.state().map(state -> state == task.state())
          .orElse(true);
      String order = orderOf(task);
      for (String key : task.candidates().keys()) {
        String after = positions.get(key);
        boolean delivered = after != null && order.compareTo(after) <= 0;
        if (inState && keys.contains(key) && !delivered) {
          pending.put(order, task);
        }
      }
    }
    return pending;
  }

  private static String orderOf(HumanTask task) {
    long nanos = task.openedAt().getEpochSecond() * 1_000_000_000L
        + task.openedAt().getNano();
    return task.state().value() + "#" + String.format("%019d", nanos) + "#"
        + task.id().value();
  }

  private static Map<String, String> positionsOf(String cursor) {
    Map<String, String> positions = new HashMap<>();
    if (cursor == null) {
      return positions;
    }
    for (String line : cursor.split("\n")) {
      String[] parts = line.split("\t", -1);
      if (parts.length != 2) {
        throw TaskError.invalidInput("O cursor da página é inválido.");
      }
      positions.put(parts[0], parts[1]);
    }
    return positions;
  }

  private static String cursorOf(Map<String, String> positions) {
    List<String> lines = new ArrayList<>();
    for (Map.Entry<String, String> position : positions.entrySet()) {
      lines.add(position.getKey() + "\t" + position.getValue());
    }
    return String.join("\n", lines);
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
        task.revision().next(), task.rejection(), task.candidates(),
        task.claim(), task.dueAt(), task.successor(), task.handedOver(),
        task.priority());
  }

  private void requireUnchanged(WorkspaceId workspace, RunStatus read) {
    if (!runStatusOf(workspace, read.run()).revision()
        .equals(read.revision())) {
      throw TaskError.conflict("O controle da execução mudou desde a leitura");
    }
  }

  private Map<TaskId, HumanTask> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }

  private Map<TaskId, ProcessData> dataOf(WorkspaceId workspace) {
    return dataSeen.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }

  private Map<RunId, RunStatus> statusesOf(WorkspaceId workspace) {
    return statuses.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
