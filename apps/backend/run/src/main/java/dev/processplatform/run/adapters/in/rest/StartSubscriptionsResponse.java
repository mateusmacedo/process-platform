package dev.processplatform.run.adapters.in.rest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.application.service.ListStartSubscriptions.Listed;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartSubscription;

/** Os vínculos por evento de um quadro, na ordem das chaves deles. */
public record StartSubscriptionsResponse(List<BindingStarts> items) {

  /**
   * Um vínculo por evento e os Inícios que ele inscreveu, da versão do processo
   * que ele fixa.
   */
  public record BindingStarts(String bindingKey, int bindingVersion,
      String processId, int processVersion, String processName,
      @Schema(format = "date-time") String activatedAt,
      List<SubscribedStart> starts) {
  }

  /**
   * Um Início inscrito: o endereço e o nome no desenho e o que o dispara, com o
   * nome do evento no sinal e na mensagem, e a data ou o ciclo e o fuso no
   * tempo. {@code nextAt} é o próximo disparo, nulo fora do tempo e quando não
   * há outro. {@code problem} diz por que o Início não dispara.
   */
  public record SubscribedStart(String nodeId, String name,
      @Schema(enumeration = {
          "timer", "signal", "message"}) String kind,
      @Schema(nullable = true) String eventName,
      @Schema(nullable = true) String timeDate,
      @Schema(nullable = true) String timeCycle,
      @Schema(nullable = true) String timeZone,
      @Schema(nullable = true, format = "date-time") String nextAt,
      @Schema(nullable = true) String problem,
      @Schema(nullable = true) LastOccurrence lastOccurrence) {
  }

  /**
   * A última ocorrência do Início: a execução pedida ao quadro ou, só na
   * recusada, o motivo da recusa.
   */
  public record LastOccurrence(@Schema(format = "date-time") String occurredAt,
      @Schema(nullable = true) String runId,
      @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
          "version-inactive", "chain-too-deep"}) String refusal) {
  }

  static StartSubscriptionsResponse of(List<Listed> listed) {
    return new StartSubscriptionsResponse(
        listed.stream().map(StartSubscriptionsResponse::bindingOf).toList());
  }

  private static BindingStarts bindingOf(Listed listed) {
    StartBinding binding = listed.binding();
    return new BindingStarts(binding.binding().key(),
        binding.binding().version(), binding.process().processId(),
        binding.process().version(), binding.processName(),
        binding.activatedAt().toString(), binding.starts().stream()
            .map(start -> startOf(listed, start)).toList());
  }

  private static SubscribedStart startOf(Listed listed,
      StartSubscription start) {
    Optional<StartSchedule> schedule = start.clock().map(StartClock::schedule);
    return new SubscribedStart(start.node(), start.name(),
        start.trigger().value(), start.eventName().orElse(null),
        schedule.map(StartSchedule::timeDate).orElse(null),
        schedule.map(StartSchedule::timeCycle).orElse(null),
        schedule.map(StartSchedule::timeZone).orElse(null),
        listed.nextOf(start).map(Instant::toString).orElse(null),
        start.problem().orElse(null), listed.lastOf(start)
            .map(StartSubscriptionsResponse::occurrenceOf).orElse(null));
  }

  private static LastOccurrence occurrenceOf(LastStart last) {
    return new LastOccurrence(last.at().toString(),
        last.run().map(RunId::value).orElse(null),
        last.refusal().map(StartRefusal::value).orElse(null));
  }
}
