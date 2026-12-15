package dev.playground.task.persistence;

import static dev.playground.task.persistence.TaskTable.number;
import static dev.playground.task.persistence.TaskTable.text;

import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.RunPause;
import dev.playground.task.core.domain.model.RunStatus;
import dev.playground.task.core.domain.model.WorkspaceId;
import java.util.HashMap;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * O registro do controle da execução como fica gravado, na partição da
 * execução ({@code WS#<ws>#RUN#<runId>} / {@code RUN}), ao lado do índice das
 * tarefas dela, e a gravação dele sobre a revisão lida.
 */
final class RunStatusItem {

  /**
   * WHY: a revisão zero é a de quem nenhum controle mudou; o item pode não
   * existir ou ter sido gravado sem mudança pela guarda da abertura, e as duas
   * formas valem como a mesma leitura.
   */
  private static final String UNCHANGED = "attribute_not_exists(pk)"
      + " OR #revision = :revision";
  private static final String WORKSPACE = "workspaceId";
  private static final String RUN = "runId";
  private static final String PAUSED = "runPaused";
  private static final String PAUSE_VERSION = "runVersion";
  private static final String CLOSED = "runClosed";
  private static final String CLOSED_VERSION = "closedVersion";
  private static final String REVISION = "revision";

  private RunStatusItem() {
  }

  static Map<String, AttributeValue> keyOf(WorkspaceId workspace, RunId run) {
    return TaskTable.keyOf(TaskTable.tasksOfRun(workspace, run),
        TaskTable.RUN_SORT_KEY);
  }

  /** O registro como fica gravado, com a revisão {@code stored}. */
  static Map<String, AttributeValue> of(WorkspaceId workspace,
      RunStatus status, Revision stored) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, status.run()));
    item.put(WORKSPACE, text(workspace.value()));
    item.put(RUN, text(status.run().value()));
    item.put(PAUSED, AttributeValue.fromBool(status.pause().paused()));
    item.put(PAUSE_VERSION, number(status.pause().runVersion()));
    item.put(CLOSED, AttributeValue.fromBool(status.closed()));
    item.put(CLOSED_VERSION, number(status.closedVersion()));
    item.put(REVISION, number(stored.value()));
    return item;
  }

  static RunStatus toStatus(Map<String, AttributeValue> item) {
    RunPause pause = new RunPause(item.get(PAUSED).bool(),
        Long.parseLong(item.get(PAUSE_VERSION).n()));
    return new RunStatus(new RunId(item.get(RUN).s()), pause,
        item.get(CLOSED).bool(), Long.parseLong(item.get(CLOSED_VERSION).n()),
        new Revision(Long.parseLong(item.get(REVISION).n())));
  }

  /** Grava o registro inteiro, só se a revisão gravada ainda for a lida. */
  static TransactWriteItem putOverRevision(String table,
      Map<String, AttributeValue> image, Revision read) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(image)
            .conditionExpression(UNCHANGED)
            .expressionAttributeNames(Map.of("#revision", REVISION))
            .expressionAttributeValues(
                Map.of(":revision", number(read.value()))))
        .build();
  }
}
