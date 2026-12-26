package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskTable.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: o lugar da tarefa na caixa de cada candidato além do primeiro, que é o
 * do próprio item da tarefa. Fica na partição dela, em
 * {@code CANDIDATE#<chave do responsável>}, só com as chaves do {@code gsi4} e
 * o id; quem lê a caixa busca a tarefa por ele. A tarefa de um candidato só
 * não tem nenhum, como a gravada antes de haver vários, nem a de ninguém.
 *
 * <p>
 * WHY: a cópia da tarefa inteira por candidato repetiria o formulário até 20
 * vezes na mesma transação, que o DynamoDB limita a 4 MB. O índice é eventual,
 * então o lugar pode aparecer depois de a tarefa ter mudado de estado ou de
 * candidatos; {@link #holds} o confere contra a tarefa lida na hora.
 */
final class CandidateItem {

  private static final String PREFIX = "CANDIDATE#";

  private CandidateItem() {
  }

  /** Os lugares da tarefa além do primeiro. */
  static List<Map<String, AttributeValue>> of(WorkspaceId workspace,
      HumanTask task) {
    List<TaskAssignee> assignees = task.candidates().assignees();
    List<Map<String, AttributeValue>> places = new ArrayList<>();
    for (TaskAssignee assignee : afterTheFirst(assignees)) {
      Map<String, AttributeValue> place = new HashMap<>(
          TaskTable.keyOf(TaskTable.task(workspace, task.id()),
              sortKeyOf(assignee.key())));
      place.put(TaskInbox.PARTITION_KEY,
          text(TaskTable.tasksOfAssignee(workspace, assignee)));
      place.put(TaskInbox.SORT_KEY, text(TaskItem.listedAt(task)));
      place.put(TaskItem.TASK, text(task.id().value()));
      places.add(place);
    }
    return places;
  }

  private static List<TaskAssignee> afterTheFirst(
      List<TaskAssignee> assignees) {
    return assignees.isEmpty()
        ? List.of()
        : assignees.subList(1, assignees.size());
  }

  static String sortKeyOf(String assigneeKey) {
    return PREFIX + assigneeKey;
  }

  /** Se o item lido do índice é um lugar, e não a tarefa. */
  static boolean isPlace(Map<String, AttributeValue> item) {
    return item.get(TaskTable.SORT_KEY).s().startsWith(PREFIX);
  }

  /** Se a tarefa ainda está nesse lugar da caixa. */
  static boolean holds(Map<String, AttributeValue> place, HumanTask task) {
    String assignee = place.get(TaskTable.SORT_KEY).s()
        .substring(PREFIX.length());
    return task.candidates().keys().contains(assignee) && TaskItem
        .listedAt(task).equals(place.get(TaskInbox.SORT_KEY).s());
  }

  /** NOTE: são até 19 itens pequenos, que cabem numa página. */
  static QueryRequest query(String table, WorkspaceId workspace, TaskId id) {
    return QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :partition AND begins_with(sk, :place)")
        .expressionAttributeValues(Map.of(":partition",
            text(TaskTable.task(workspace, id)), ":place", text(PREFIX)))
        .consistentRead(true).build();
  }

  /** As remoções dos lugares gravados que a tarefa não tem mais. */
  static List<TransactWriteItem> removals(String table,
      List<Map<String, AttributeValue>> stored, WorkspaceId workspace,
      HumanTask task) {
    Set<String> kept = new HashSet<>();
    for (Map<String, AttributeValue> place : of(workspace, task)) {
      kept.add(place.get(TaskTable.SORT_KEY).s());
    }
    List<TransactWriteItem> removals = new ArrayList<>();
    for (Map<String, AttributeValue> place : stored) {
      String sortKey = place.get(TaskTable.SORT_KEY).s();
      if (!kept.contains(sortKey)) {
        removals.add(TaskTable.delete(table,
            TaskTable.keyOf(TaskTable.task(workspace, task.id()), sortKey)));
      }
    }
    return removals;
  }
}
