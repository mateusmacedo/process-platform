package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;

/**
 * A ocorrência que espera vaga como texto JSON: o pedido inteiro, com os dados
 * do evento, e a causa, a correlação e a cadeia da mensagem que a trouxe.
 *
 * <p>
 * SAFETY: a falha de leitura ou de escrita não leva a do Jackson como causa,
 * porque a mensagem dela pode citar um dado do evento, e a exceção vai para o
 * log.
 */
final class OccurrenceWaitJson {

  /** NOTE: o decimal do evento é lido como {@code BigDecimal}, sem perda. */
  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

  record Entry(String boardId, String bindingKey, int bindingVersion,
      String runId, String title, String occurrenceId, Start start,
      String columnId, String since, String causationId,
      String correlationId, Chain chain) {
  }

  /** O Início da ocorrência, com os dados que o evento trouxe. */
  record Start(String nodeId, String kind, String definitionId,
      Map<String, Object> values) {
  }

  /** A cadeia de automações do pedido; a profundidade zero não tem nenhuma. */
  record Chain(int depth, String automationId, String eventId) {
  }

  private OccurrenceWaitJson() {
  }

  static String write(OccurrenceWait wait) {
    EventStartRequest request = wait.request();
    RunStartPoint start = request.occurrence().start();
    ChainLink chain = wait.chain();
    Entry entry = new Entry(request.board().value(), request.key().value(),
        request.bindingVersion(), request.run().value(), request.title(),
        request.occurrence().id(),
        new Start(start.nodeId(), start.kind(), start.definitionId(),
            start.values()),
        wait.column().value(), wait.since().toString(),
        wait.cause().causationId(), wait.cause().correlationId(),
        new Chain(chain.depth(), chain.automationId(), chain.eventId()));
    try {
      return JSON.writeValueAsString(entry);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException(
          "a ocorrência que espera vaga não tem forma de JSON");
    }
  }

  static OccurrenceWait read(String json) {
    Entry entry;
    try {
      entry = JSON.readValue(json, Entry.class);
    } catch (JsonProcessingException | IllegalArgumentException unexpected) {
      throw new IllegalStateException(
          "a ocorrência que espera vaga foi gravada fora do JSON");
    }
    Start start = entry.start();
    EventOccurrence occurrence = new EventOccurrence(entry.occurrenceId(),
        new RunStartPoint(start.nodeId(), start.kind(), start.definitionId(),
            start.values()));
    EventStartRequest request = new EventStartRequest(
        new BoardId(entry.boardId()), new BindingKey(entry.bindingKey()),
        entry.bindingVersion(), new RunId(entry.runId()), entry.title(),
        occurrence);
    Chain chain = entry.chain();
    return new OccurrenceWait(request, new ColumnId(entry.columnId()),
        Instant.parse(entry.since()),
        new Causation(entry.causationId(), entry.correlationId()),
        new ChainLink(chain.depth(), chain.automationId(), null,
            chain.eventId()));
  }
}
