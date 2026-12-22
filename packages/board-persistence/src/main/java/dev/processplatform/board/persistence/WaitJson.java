package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.RunId;

/**
 * A espera por vaga gravada como texto JSON: no item do cartão, o resumo
 * {@code capacityWait}, e no item da fila da coluna ({@link WaitItem}), a
 * mesma espera. Os campos de pedido descrevem o que abriu a espera, e
 * {@code joined}, os seguintes da mesma coluna, na ordem.
 *
 * <p>
 * NOTE: {@code joined} ausente vale nenhum pedido a mais, como na espera
 * gravada antes dele existir.
 */
final class WaitJson {

  private static final ObjectMapper JSON = new ObjectMapper();

  record Entry(String columnId, String milestone, String runId, String cardId,
      String request, String correlationId, String since, String deadline,
      String state,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Joined> joined) {
  }

  /** Um pedido que entrou na espera depois do que a abriu. */
  record Joined(String milestone, String request, String correlationId) {
  }

  private WaitJson() {
  }

  static String write(CapacityWait wait) {
    CardMilestones.Request opening = wait.opening();
    List<Joined> joined = new ArrayList<>();
    for (CardMilestones.Request request : wait.requests().subList(1,
        wait.requests().size())) {
      joined.add(new Joined(request.milestone(), request.eventId().value(),
          request.correlationId()));
    }
    Entry entry = new Entry(wait.column().value(), opening.milestone(),
        wait.run().value(), wait.card().value(), opening.eventId().value(),
        opening.correlationId(), wait.since().toString(),
        wait.deadline().toString(), wait.state().value(), joined);
    try {
      return JSON.writeValueAsString(entry);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("espera sem forma de JSON", unexpected);
    }
  }

  static Optional<CapacityWait> read(String json) {
    if (json == null) {
      return Optional.empty();
    }
    Entry entry;
    try {
      entry = JSON.readValue(json, Entry.class);
    } catch (JsonProcessingException | IllegalArgumentException unexpected) {
      throw new IllegalStateException("espera gravada fora do JSON",
          unexpected);
    }
    CapacityWait.State state = CapacityWait.State.of(entry.state())
        .orElseThrow(() -> new IllegalStateException(
            "espera com estado desconhecido"));
    return Optional.of(new CapacityWait(new ColumnId(entry.columnId()),
        new RunId(entry.runId()), new CardId(entry.cardId()),
        requestsOf(entry), Instant.parse(entry.since()),
        Instant.parse(entry.deadline()), state));
  }

  private static List<CardMilestones.Request> requestsOf(Entry entry) {
    List<CardMilestones.Request> requests = new ArrayList<>();
    requests.add(new CardMilestones.Request(entry.milestone(),
        new IdempotencyKey(entry.request()), entry.correlationId()));
    if (entry.joined() == null) {
      return requests;
    }
    for (Joined joined : entry.joined()) {
      requests.add(new CardMilestones.Request(joined.milestone(),
          new IdempotencyKey(joined.request()), joined.correlationId()));
    }
    return requests;
  }
}
