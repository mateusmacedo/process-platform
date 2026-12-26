package dev.processplatform.task.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033). A
 * tarefa fica em {@code WS#<ws>#TASK#<taskId>} / {@code TASK}, e o índice das
 * tarefas da execução em {@code WS#<ws>#RUN#<runId>} / {@code TASK#<taskId>},
 * gravado com a tarefa e lido com leitura forte; na mesma partição, em
 * {@code RUN}, fica o registro do controle da execução (pausa, retomada e
 * encerramento). O índice {@code gsi1} lista
 * as tarefas do workspace, sob {@code WS#<ws>#TASKS}, e o {@code gsi2} as do
 * quadro, sob {@code WS#<ws>#BOARD#<boardId>#TASKS}, os dois ordenados por
 * {@code <estado>#<abertaEm>#<taskId>}; o {@code gsi4} lista as tarefas de cada
 * responsável, sob {@code WS#<ws>#ASSIGNEE#<chave do responsável>} e na mesma
 * ordem: o item da tarefa leva a chave do primeiro candidato, e cada um dos
 * outros tem um item na partição da tarefa, em
 * {@code CANDIDATE#<chave do responsável>}. O recibo da chave do contexto fica
 * em
 * {@code WS#<ws>#IDEMPOTENCY#<autor>#<chave>} / {@code TASK#<taskId>} (ou
 * {@code RUN#<runId>}, o do registro da execução), e cada
 * evento da outbox, o item da lib {@code outbox}, em
 * {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT}; o
 * índice esparso {@code gsi3} lista a outbox pendente, sob
 * {@code WS#<ws>#OUTBOX} e ordenada por {@code <gravadoEm>#<eventId>}, e o
 * {@code gsi5}, o registro de mudanças do workspace (ADR 0045). O histórico
 * da tarefa fica na partição dela, em {@code ACTIVITY#<instante>#<eventId>},
 * sem expiração. Os arquivos enviados também ficam nela, em
 * {@code FILE#<fileId>}, com o contador dos envios em {@code FILES}, os dois
 * com expiração. Os dados do processo que a tarefa mostra ficam nela, em
 * {@code DATA}, fora dos índices e só quando há.
 */
final class TaskTable {

  static final String PARTITION_KEY = "pk";
  static final String SORT_KEY = "sk";
  static final String TASK_SORT_KEY = "TASK";
  static final String DATA_SORT_KEY = "DATA";
  static final String TASK_PREFIX = "TASK#";
  static final String RUN_SORT_KEY = "RUN";
  static final String RUN_PREFIX = "RUN#";
  static final String ACTIVITY_PREFIX = "ACTIVITY#";
  static final String SEPARATOR = "#";

  /**
   * WHY: as chaves dos índices ordenam como texto; com largura fixa, a ordem
   * do texto é a do tempo (o {@code Instant.toString} encurta as frações).
   */
  private static final DateTimeFormatter SORTABLE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
      .withZone(ZoneOffset.UTC);

  private TaskTable() {
  }

  static String task(WorkspaceId workspace, TaskId id) {
    return "WS#" + workspace.value() + "#TASK#" + id.value();
  }

  static String tasksOfRun(WorkspaceId workspace, RunId run) {
    return "WS#" + workspace.value() + "#RUN#" + run.value();
  }

  /** A tarefa na chave de ordenação: no índice da execução e no recibo. */
  static String taskSortKey(TaskId id) {
    return TASK_PREFIX + id.value();
  }

  /** A execução na chave de ordenação do recibo do registro dela. */
  static String runSortKey(RunId run) {
    return RUN_PREFIX + run.value();
  }

  static String activity(Instant occurredAt, String eventId) {
    return ACTIVITY_PREFIX + sortable(occurredAt) + SEPARATOR + eventId;
  }

  static String tasks(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#TASKS";
  }

  static String tasksOfBoard(WorkspaceId workspace, BoardId board) {
    return "WS#" + workspace.value() + "#BOARD#" + board.value() + "#TASKS";
  }

  /** O começo das partições do {@code gsi4} no workspace. */
  static String assigneesOf(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#ASSIGNEE#";
  }

  static String tasksOfAssignee(WorkspaceId workspace,
      TaskAssignee assignee) {
    return assigneesOf(workspace) + assignee.key();
  }

  static String receipt(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    return "WS#" + workspace.value() + "#IDEMPOTENCY#" + actor.value() + "#"
        + key.value();
  }

  static String sortable(Instant instant) {
    return SORTABLE.format(instant);
  }

  static Map<String, AttributeValue> keyOf(String partition, String sort) {
    return Map.of(PARTITION_KEY, text(partition), SORT_KEY, text(sort));
  }

  static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }

  static AttributeValue number(long value) {
    return AttributeValue.fromN(Long.toString(value));
  }

  /** Grava o item como vier, sem condição. */
  static TransactWriteItem put(String table, Map<String, AttributeValue> item) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)).build();
  }

  static TransactWriteItem delete(String table,
      Map<String, AttributeValue> key) {
    return TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table).key(key)).build();
  }

  /** O autor gravado: o id da pessoa ou {@code system}. */
  static Actor actor(String stored) {
    if (Actor.system().value().equals(stored)) {
      return Actor.system();
    }
    return Actor.of(new PersonId(stored));
  }

  /** O valor de enum que o item guarda, pelo texto com que foi gravado. */
  static <E extends Enum<E>> E stored(E[] constants,
      Function<E, String> valueOf, String value) {
    for (E constant : constants) {
      if (valueOf.apply(constant).equals(value)) {
        return constant;
      }
    }
    throw new IllegalStateException("valor gravado desconhecido: " + value);
  }
}
