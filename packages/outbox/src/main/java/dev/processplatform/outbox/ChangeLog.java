package dev.processplatform.outbox;

import static dev.processplatform.outbox.ItemAttributes.text;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o registro de mudanças do workspace (ADR 0045). Cada item da outbox
 * leva as chaves do índice esparso {@code gsi5}, {@code WS#<ws>#CHANGES} e
 * {@code <instante do fato>#<eventId>}, com o instante de largura fixa, mais
 * o tipo do recurso que o fato mudou e o escopo dele, os ids que o fato
 * conhece. Nada é gravado além do item da outbox, que vence com ele; o índice
 * projeta só o que o {@link ChangeLogReader} lê.
 */
public final class ChangeLog {

  public static final String INDEX = "gsi5";
  public static final String PARTITION = "gsi5pk";
  public static final String SORT = "gsi5sk";
  static final String RESOURCE_TYPE = "resourceType";
  static final String BOARD_ID = "scopeBoardId";
  static final String CARD_ID = "scopeCardId";
  static final String RUN_ID = "scopeRunId";
  static final String TASK_ID = "scopeTaskId";
  private static final String SEPARATOR = "#";
  private static final int INSTANT_LENGTH = 30;

  private ChangeLog() {
  }

  static String partition(String workspaceId) {
    return "WS#" + workspaceId + "#CHANGES";
  }

  /**
   * Grava no item as chaves do índice, o tipo do recurso e o escopo.
   *
   * <p>
   * WHY: a ordem é a do instante da gravação, e não a do fato. Um fato
   * carimbado antes de uma espera (o {@code access}, outro serviço) chegaria ao
   * índice com instante mais velho que a margem da leitura e ficaria atrás de
   * um cursor já entregue.
   */
  static void write(Map<String, AttributeValue> item, String workspaceId,
      OutboxEvent event, Instant recordedAt, Entry entry) {
    Position position = new Position(recordedAt, event.eventId());
    item.put(PARTITION, text(partition(workspaceId)));
    item.put(SORT, text(position.sortKey()));
    item.put(RESOURCE_TYPE, text(entry.resourceType()));
    Scope scope = entry.scope();
    scope.boardId().ifPresent(id -> item.put(BOARD_ID, text(id)));
    scope.cardId().ifPresent(id -> item.put(CARD_ID, text(id)));
    scope.runId().ifPresent(id -> item.put(RUN_ID, text(id)));
    scope.taskId().ifPresent(id -> item.put(TASK_ID, text(id)));
  }

  /** O que o fato mudou: o tipo do recurso e o escopo dele. */
  public record Entry(String resourceType, Scope scope) {

    public Entry {
      Objects.requireNonNull(resourceType, RESOURCE_TYPE);
      Objects.requireNonNull(scope, "scope");
    }
  }

  /** Os ids que o fato conhece; o ausente fica fora do item. */
  public record Scope(Optional<String> boardId, Optional<String> cardId,
      Optional<String> runId, Optional<String> taskId) {

    public static final Scope NONE = new Scope(Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty());

    public Scope {
      Objects.requireNonNull(boardId, "boardId");
      Objects.requireNonNull(cardId, "cardId");
      Objects.requireNonNull(runId, "runId");
      Objects.requireNonNull(taskId, "taskId");
    }

    public Scope withBoard(String id) {
      return new Scope(Optional.of(id), cardId, runId, taskId);
    }

    public Scope withCard(String id) {
      return new Scope(boardId, Optional.of(id), runId, taskId);
    }

    public Scope withRun(String id) {
      return new Scope(boardId, cardId, Optional.of(id), taskId);
    }

    public Scope withTask(String id) {
      return new Scope(boardId, cardId, runId, Optional.of(id));
    }
  }

  /**
   * O lugar de um item no registro: o instante e o {@code eventId}, na ordem
   * da chave. O começo do registro num instante tem o {@code eventId} vazio,
   * que vem antes de qualquer item desse instante.
   */
  public record Position(Instant at, String eventId) {

    public Position {
      Objects.requireNonNull(at, "at");
      Objects.requireNonNull(eventId, "eventId");
    }

    String sortKey() {
      return ItemAttributes.sortable(at) + SEPARATOR + eventId;
    }

    /** A posição da chave gravada, vazia quando ela não está no formato. */
    static Optional<Position> of(String sortKey) {
      boolean separated = sortKey.length() > INSTANT_LENGTH
          && sortKey.startsWith(SEPARATOR, INSTANT_LENGTH);
      if (!separated) {
        return Optional.empty();
      }
      try {
        Instant at = ItemAttributes
            .fromSortable(sortKey.substring(0, INSTANT_LENGTH));
        return Optional.of(new Position(at,
            sortKey.substring(INSTANT_LENGTH + SEPARATOR.length())));
      } catch (DateTimeParseException notAnInstant) {
        return Optional.empty();
      }
    }
  }
}
