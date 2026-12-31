package dev.processplatform.run.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033). A
 * execução fica em {@code WS#<ws>#RUN#<runId>} / {@code RUN}, numa partição
 * dela. O índice {@code gsi1} lista as execuções do workspace, sob
 * {@code WS#<ws>#RUNS} e ordenadas por
 * {@code <ciclo de vida>#<iniciadaEm>#<runId>}, e o {@code gsi2} as do cartão,
 * sob {@code WS#<ws>#CARD#<cardId>#RUNS} e ordenadas por
 * {@code <iniciadaEm>#<runId>}. O recibo da chave do contexto fica em
 * {@code WS#<ws>#IDEMPOTENCY#<autor>#<chave>} / {@code RUN#<runId>}, e cada
 * evento da outbox, o item da lib {@code outbox}, em
 * {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT}; o
 * índice esparso {@code gsi3} lista a outbox pendente, sob
 * {@code WS#<ws>#OUTBOX} e ordenada por {@code <gravadoEm>#<eventId>}. A
 * linha do tempo fica na partição da execução, um registro por fato em
 * {@code TIMELINE#<revisão>#<posição>}, como cada incidente, em
 * {@code INCIDENT#<incidentId>}; o índice esparso {@code gsi4} lista os
 * incidentes abertos, sob {@code WS#<ws>#INCIDENTS#open} e ordenados por
 * {@code <abertoEm>#<runId>#<incidentId>} (ADR 0043). Na mesma partição
 * {@code MIGRATIONS#OPEN}, o {@code gsi4} lista os registros de migração não
 * terminados de todos os workspaces, para o reconciliador; essa partição é
 * única, sem o prefixo do workspace, porque a varredura é global (decisão
 * registrada no relatório da entrega 11). Pelo mesmo motivo, a partição
 * {@code MESSAGES#RETAINED} dele lista, pelo vencimento, as mensagens guardadas
 * sem quem as espere ({@link DynamoRetainedMessages}, ADR 0057). As inscrições
 * dos Inícios por evento têm uma partição por workspace, e cada ocorrência deles
 * e cada chave de correlação que ela reserva, uma própria
 * ({@link DynamoStartSubscriptions} e {@link DynamoStartOccurrences}).
 */
final class RunTable {

  static final String PARTITION_KEY = "pk";
  static final String SORT_KEY = "sk";
  static final String RUN_SORT_KEY = "RUN";
  static final String RUN_PREFIX = "RUN#";
  static final String TIMELINE_PREFIX = "TIMELINE#";
  static final String INCIDENT_PREFIX = "INCIDENT#";
  static final String SEPARATOR = "#";

  /**
   * WHY: as chaves dos índices ordenam como texto; com largura fixa, a ordem
   * do texto é a do tempo (o {@code Instant.toString} encurta as frações).
   */
  private static final DateTimeFormatter SORTABLE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
      .withZone(ZoneOffset.UTC);

  private RunTable() {
  }

  static String run(WorkspaceId workspace, RunId id) {
    return "WS#" + workspace.value() + "#RUN#" + id.value();
  }

  /** A partição das entregas já aplicadas que a execução arquivou. */
  static String applied(WorkspaceId workspace, RunId id) {
    return run(workspace, id) + "#APPLIED";
  }

  /**
   * A partição de quem escuta o sinal desse nome; {@code null} é a de quem
   * escuta qualquer sinal.
   */
  static String signalSubscribers(WorkspaceId workspace, String signalName) {
    String base = "WS#" + workspace.value() + "#SUB#";
    return signalName == null
        ? base + "any-signal"
        : base + "signal#" + signalName;
  }

  /** A partição de quem espera a mensagem desse nome. */
  static String messageSubscribers(WorkspaceId workspace,
      String messageName) {
    return "WS#" + workspace.value() + "#SUB#message#" + messageName;
  }

  /** A partição das mensagens desse nome guardadas sem quem as espere. */
  static String retained(WorkspaceId workspace, String messageName) {
    return "WS#" + workspace.value() + "#RETAINED#" + messageName;
  }

  /** A partição dos vínculos por evento do workspace. */
  static String startBindings(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#STARTS";
  }

  /** A partição da última ocorrência de cada Início dos vínculos do quadro. */
  static String lastStarts(WorkspaceId workspace, BoardId board) {
    return "WS#" + workspace.value() + "#STARTS#BOARD#" + board.value();
  }

  /** A partição do que o mesmo instante, sinal ou mensagem iniciou. */
  static String startOccurrences(WorkspaceId workspace, String cause) {
    return "WS#" + workspace.value() + "#OCCURRENCE#" + cause;
  }

  /** A partição das chaves de correlação reservadas do processo. */
  static String startKeys(WorkspaceId workspace, String processId) {
    return "WS#" + workspace.value() + "#CORRELATION#" + processId;
  }

  /** A partição da espera escolhida para a mensagem. */
  static String messageDestination(WorkspaceId workspace, String messageId) {
    return "WS#" + workspace.value() + "#MESSAGE#" + messageId;
  }

  static String runs(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#RUNS";
  }

  static String runsOfCard(WorkspaceId workspace, CardId card) {
    return "WS#" + workspace.value() + "#CARD#" + card.value() + "#RUNS";
  }

  static String openIncidents(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#INCIDENTS#open";
  }

  static String receipt(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    return "WS#" + workspace.value() + "#IDEMPOTENCY#" + actor.value() + "#"
        + key.value();
  }

  /**
   * WHY: a revisão e a posição em largura fixa ordenam como texto na ordem em
   * que os fatos foram gravados, também os do mesmo instante.
   */
  static String timeline(Revision version, int position) {
    return TIMELINE_PREFIX + String.format("%019d", version.value()) + "#"
        + String.format("%04d", position);
  }

  static String receiptOf(RunId id) {
    return RUN_PREFIX + id.value();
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
