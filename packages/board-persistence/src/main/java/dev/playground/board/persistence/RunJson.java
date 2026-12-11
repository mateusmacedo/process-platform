package dev.playground.board.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.board.core.domain.model.BindingKey;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.ProcessVersionRef;
import dev.playground.board.core.domain.model.RunId;
import dev.playground.board.core.domain.model.RunReservation;
import dev.playground.board.core.domain.model.RunTrigger;
import java.time.Instant;
import java.util.Optional;

/**
 * A execução reservada no cartão, gravada como texto JSON no item dele; o
 * {@code runId} fica fora do JSON, num atributo próprio, para a liberação
 * conferir a execução numa condição da gravação.
 */
final class RunJson {

  private static final ObjectMapper JSON = new ObjectMapper();

  record Entry(String bindingKey, int bindingVersion, String processId,
      int processVersion, String trigger, String requestedBy,
      String requestKey, String reservedAt) {
  }

  private RunJson() {
  }

  static String write(RunReservation reservation) {
    Entry entry = new Entry(reservation.binding().value(),
        reservation.bindingVersion(), reservation.process().processId(),
        reservation.process().number(), reservation.trigger().value(),
        reservation.requestedBy(), reservation.requestKey().value(),
        reservation.reservedAt().toString());
    try {
      return JSON.writeValueAsString(entry);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("reserva sem forma de JSON", unexpected);
    }
  }

  static Optional<RunReservation> read(String runId, String json) {
    if (runId == null) {
      return Optional.empty();
    }
    Entry entry;
    try {
      entry = JSON.readValue(json, Entry.class);
    } catch (JsonProcessingException | IllegalArgumentException unexpected) {
      throw new IllegalStateException("reserva gravada fora do JSON",
          unexpected);
    }
    RunTrigger trigger = RunTrigger.of(entry.trigger()).orElseThrow(
        () -> new IllegalStateException("reserva com início desconhecido"));
    return Optional.of(new RunReservation(new RunId(runId),
        new BindingKey(entry.bindingKey()), entry.bindingVersion(),
        new ProcessVersionRef(entry.processId(), entry.processVersion()),
        trigger, entry.requestedBy(), new IdempotencyKey(entry.requestKey()),
        Instant.parse(entry.reservedAt())));
  }
}
