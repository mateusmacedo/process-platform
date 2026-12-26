package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;

/**
 * As ocorrências do vínculo por evento "contract-review" na versão 2, cujo
 * cartão nasce em "Fazendo", que os testes repetem.
 */
final class OccurrenceSamples {

  /** O dado do evento que não pode aparecer fora do pedido de execução. */
  static final String SECRET = "valor-que-ninguem-ve";
  static final String TITLE = "Compras: Pedido chegou";
  static final int VERSION = 2;

  private OccurrenceSamples() {
  }

  static BoardBindingVersion binding(int version,
      AutomatedMoveAtCapacity atCapacity) {
    BindingTerms terms = new BindingTerms(new BindingTrigger.ByEvent(DOING),
        BindingSamples.PROCESS, List.of(), List.of(),
        ManualColumnChanges.ALLOWED, atCapacity);
    return BindingSamples.byEvent(ID, BindingSamples.REVIEW, version, terms,
        BindingSamples.message("order", "Pedido"),
        BindingSamples.timer("monthly"));
  }

  static EventStartRequest request(String occurrence) {
    return request(occurrence, VERSION, "order");
  }

  static EventStartRequest request(String occurrence, int version,
      String startNode) {
    RunStartPoint start = RunStartPoint.byEvent(startNode,
        ProcessStart.Kind.MESSAGE, "def-order", Map.of("cliente", SECRET));
    return new EventStartRequest(ID, BindingSamples.REVIEW, version,
        new RunId("run-" + occurrence), TITLE,
        new EventOccurrence(occurrence, start));
  }

  static CreateCardForEventStart.Command command(EventStartRequest request,
      String eventId) {
    return new CreateCardForEventStart.Command(delivery(eventId), request, 0,
        Optional.empty());
  }

  static Delivery delivery(String eventId) {
    return new Delivery(WORKSPACE, new IdempotencyKey(eventId),
        "correlation-1");
  }

  /** A ocorrência na fila de "Fazendo" desde {@code since}. */
  static OccurrenceWait waiting(PurchasesBoard purchases, String occurrence,
      Instant since) {
    OccurrenceWait wait = new OccurrenceWait(request(occurrence), DOING,
        since, new Causation("evt-" + occurrence, "correlation-1"),
        ChainLink.person());
    purchases.occurrences.put(WORKSPACE, wait);
    return wait;
  }
}
