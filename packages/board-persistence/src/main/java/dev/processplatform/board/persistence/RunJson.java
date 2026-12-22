package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.RunTrigger;

/**
 * A execução reservada no cartão, gravada como texto JSON no item dele; o
 * {@code runId} fica fora do JSON, num atributo próprio, para a liberação
 * conferir a execução numa condição da gravação.
 */
final class RunJson {

  private static final ObjectMapper JSON = new ObjectMapper();

  /**
   * WHY: a revisão do marco só entra no JSON depois do primeiro pedido de
   * marco, e o campo desconhecido é ignorado na leitura, para a reserva
   * gravada por uma versão do serviço ser lida pela outra durante a troca.
   */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Entry(String bindingKey, int bindingVersion, String processId,
      int processVersion, String trigger, String requestedBy,
      String requestKey, String reservedAt,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) long milestoneVersion) {
  }

  private RunJson() {
  }

  static String write(RunReservation reservation) {
    Entry entry = new Entry(reservation.binding().value(),
        reservation.bindingVersion(), reservation.process().processId(),
        reservation.process().number(), reservation.trigger().value(),
        reservation.requestedBy(), reservation.requestKey().value(),
        reservation.reservedAt().toString(), reservation.milestoneVersion());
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
        Instant.parse(entry.reservedAt()), entry.milestoneVersion()));
  }
}
