package dev.processplatform.task.persistence;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * NOTE: uma página das tarefas de algumas chaves de responsável sobre o
 * {@code gsi4}: uma consulta por partição (uma por chave), cada uma na ordem
 * {@code <estado>#<abertaEm>#<taskId>}, juntas na mesma ordem (junção
 * ordenada), com o estado pedido como começo da chave de ordenação. O cursor
 * guarda, para cada partição, a chave de ordenação da última tarefa dela já
 * entregue; a partição que não está no cursor começa do início, e a do cursor
 * que não está no pedido é esquecida.
 *
 * <p>
 * WHY: a página só entrega até a menor chave em que alguma consulta parou
 * antes do fim; depois dela pode haver, nessa partição, uma tarefa que vem
 * antes das que as outras partições trouxeram.
 */
final class TaskInbox {

  static final String INDEX = "gsi4";
  private static final String PARTITION_KEY = "gsi4pk";
  private static final String SORT_KEY = "gsi4sk";
  private static final String LINES = "\n";
  private static final String FIELDS = "\t";
  private static final int SORT_KEY_PARTS = 3;
  private static final String INVALID_CURSOR = "O cursor da página é"
      + " inválido.";

  private final WorkspaceId workspace;
  private final List<String> partitions;
  private final Optional<String> statePrefix;
  private final int limit;
  private final Map<String, String> positions;

  private TaskInbox(WorkspaceId workspace, List<String> partitions,
      Optional<String> statePrefix, int limit,
      Map<String, String> positions) {
    this.workspace = workspace;
    this.partitions = List.copyOf(partitions);
    this.statePrefix = statePrefix;
    this.limit = limit;
    this.positions = Map.copyOf(positions);
  }

  private record Found(String partition, String sortKey,
      Map<String, AttributeValue> item) {
  }

  static TaskInbox of(WorkspaceId workspace,
      Tasks.AssigneeListing listing) {
    List<String> partitions = new ArrayList<>();
    for (TaskAssignee assignee : listing.assignees()) {
      partitions.add(TaskTable.tasksOfAssignee(workspace, assignee));
    }
    partitions.sort(Comparator.naturalOrder());
    Optional<String> prefix = listing.state().map(TaskState::value)
        .map(state -> state + TaskTable.SEPARATOR);
    Map<String, String> positions = positionsOf(workspace, partitions,
        prefix, listing.cursor());
    return new TaskInbox(workspace, partitions, prefix, listing.limit(),
        positions);
  }

  /** Uma consulta por partição, na ordem de {@link #partitions}. */
  List<QueryRequest> queries(String table) {
    List<QueryRequest> queries = new ArrayList<>();
    for (String partition : partitions) {
      queries.add(query(table, partition));
    }
    return queries;
  }

  /** Junta as respostas, na ordem das consultas, numa página. */
  Tasks.Results page(List<QueryResponse> responses) {
    List<Found> found = new ArrayList<>();
    Optional<String> bound = Optional.empty();
    for (int index = 0; index < responses.size(); index++) {
      QueryResponse response = responses.get(index);
      String partition = partitions.get(index);
      for (Map<String, AttributeValue> item : response.items()) {
        found.add(new Found(partition, item.get(SORT_KEY).s(), item));
      }
      Map<String, AttributeValue> stopped = response.lastEvaluatedKey();
      if (!stopped.isEmpty()) {
        bound = earliest(bound, stopped.get(SORT_KEY).s());
      }
    }
    found.sort(Comparator.comparing(Found::sortKey));
    Map<String, String> next = new TreeMap<>(positions);
    List<HumanTask> tasks = new ArrayList<>();
    for (Found one : found) {
      if (tasks.size() == limit || isBeyond(one.sortKey(), bound)) {
        break;
      }
      tasks.add(TaskItem.toTask(one.item()));
      next.put(one.partition(), one.sortKey());
    }
    boolean more = bound.isPresent() || found.size() > tasks.size();
    String cursor = null;
    if (more) {
      cursor = cursorOf(next);
    }
    return new Tasks.Results(tasks, cursor);
  }

  private QueryRequest query(String table, String partition) {
    Map<String, AttributeValue> values = new HashMap<>();
    values.put(":partition", TaskTable.text(partition));
    String condition = PARTITION_KEY + " = :partition";
    if (statePrefix.isPresent()) {
      values.put(":state", TaskTable.text(statePrefix.get()));
      condition += " AND begins_with(" + SORT_KEY + ", :state)";
    }
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .indexName(INDEX).keyConditionExpression(condition)
        .expressionAttributeValues(values).limit(limit);
    String after = positions.get(partition);
    if (after != null) {
      request.exclusiveStartKey(startAfter(partition, after));
    }
    return request.build();
  }

  /**
   * NOTE: a chave de início do índice leva também a chave da tabela, que sai
   * do id da tarefa no fim da chave de ordenação.
   */
  private Map<String, AttributeValue> startAfter(String partition,
      String sortKey) {
    String taskId = sortKey.split(TaskTable.SEPARATOR, SORT_KEY_PARTS)[2];
    return Map.of(TaskTable.PARTITION_KEY,
        TaskTable.text(TaskTable.task(workspace, new TaskId(taskId))),
        TaskTable.SORT_KEY, TaskTable.text(TaskTable.TASK_SORT_KEY),
        PARTITION_KEY, TaskTable.text(partition), SORT_KEY,
        TaskTable.text(sortKey));
  }

  private static Optional<String> earliest(Optional<String> bound,
      String reached) {
    if (bound.isPresent() && bound.get().compareTo(reached) <= 0) {
      return bound;
    }
    return Optional.of(reached);
  }

  private static boolean isBeyond(String sortKey, Optional<String> bound) {
    return bound.isPresent() && sortKey.compareTo(bound.get()) > 0;
  }

  private static String cursorOf(Map<String, String> positions) {
    List<String> lines = new ArrayList<>();
    for (Map.Entry<String, String> position : positions.entrySet()) {
      lines.add(position.getKey() + FIELDS + position.getValue());
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(
        String.join(LINES, lines).getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra lista (outro workspace ou estado) é recusado aqui;
   * a partição do cursor que o pedido não traz mais (o papel perdido) é
   * esquecida, e não recusada.
   */
  private static Map<String, String> positionsOf(WorkspaceId workspace,
      List<String> partitions, Optional<String> statePrefix, String cursor) {
    Map<String, String> read = new HashMap<>();
    if (cursor == null) {
      return read;
    }
    String text = decoded(cursor);
    if (text.isEmpty()) {
      return read;
    }
    String ofWorkspace = TaskTable.assigneesOf(workspace);
    for (String line : text.split(LINES, -1)) {
      String[] fields = line.split(FIELDS, -1);
      if (fields.length != 2 || !fields[0].startsWith(ofWorkspace)
          || !isSortKey(fields[1], statePrefix)) {
        throw TaskError.invalidInput(INVALID_CURSOR);
      }
      if (partitions.contains(fields[0])) {
        read.put(fields[0], fields[1]);
      }
    }
    return read;
  }

  private static boolean isSortKey(String sortKey,
      Optional<String> statePrefix) {
    return sortKey.startsWith(statePrefix.orElse("")) && sortKey
        .split(TaskTable.SEPARATOR, SORT_KEY_PARTS).length == SORT_KEY_PARTS;
  }

  private static String decoded(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException malformed) {
      throw TaskError.invalidInput(INVALID_CURSOR);
    }
  }
}
