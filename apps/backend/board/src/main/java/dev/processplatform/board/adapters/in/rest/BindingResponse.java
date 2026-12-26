package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessStart;

/**
 * O vínculo numa versão: o gatilho, a versão publicada do
 * processo, os marcos com a coluna de cada um, as colunas protegidas, a
 * mudança manual de coluna durante a execução, o que o marco faz na coluna
 * cheia pelo limite rígido ({@code wait}, esperar a vaga, ou {@code exceed},
 * passar do limite; {@code exceed} nas versões gravadas antes da opção),
 * quem gravou a versão, e
 * quando, e se ela está em uso ({@code active} falso na versão que a remoção
 * gravou, com quem removeu e quando). {@code occurrences} traz as ocorrências
 * de evento que não viraram cartão, só na lista dos vínculos e quando há
 * alguma.
 */
public record BindingResponse(String bindingKey, int version,
    TriggerResponse trigger, String processId, int processVersion,
    List<MilestoneResponse> milestones, List<String> guardedColumnIds,
    String manualColumnChangesDuringRun, String onAutomatedMoveAtCapacity,
    String activatedBy,
    String activatedAt, boolean active,
    @JsonInclude(JsonInclude.Include.NON_NULL) OccurrencesResponse occurrences) {

  /**
   * O gatilho: por coluna ({@code column}), o {@code card.enteredColumn} de
   * origem {@code human}, com a coluna, o filtro de tipo e, quando a pessoa
   * escolheu, o Início por onde a execução começa; ou por evento
   * ({@code event}), o {@code process.startOccurred} de origem
   * {@code system}, com a coluna em que o cartão nasce e os Inícios que o
   * vínculo espera. Sem tipo do catálogo, {@code cardTypeId} é {@code null}.
   */
  public record TriggerResponse(
      @Schema(enumeration = {
          "column", "event"}) String kind,
      String event,
      String origin,
      String columnId, String cardTypeMatch,
      @Schema(nullable = true) String cardTypeId,
      @JsonInclude(JsonInclude.Include.NON_NULL) String startNodeId,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<EventStartResponse> starts) {

    static TriggerResponse of(BoardBindingVersion binding) {
      return switch (binding.trigger()) {
        case BindingTrigger.ByColumn byColumn -> new TriggerResponse(
            byColumn.value(), BindingTrigger.ByColumn.EVENT,
            BindingTrigger.ByColumn.ORIGIN, byColumn.column().value(),
            byColumn.cardType().kind().value(),
            byColumn.cardType().type().map(CardTypeId::value).orElse(null),
            byColumn.start().orElse(null), List.of());
        case BindingTrigger.ByEvent byEvent -> new TriggerResponse(
            byEvent.value(), BindingTrigger.ByEvent.EVENT,
            BindingTrigger.ByEvent.ORIGIN, byEvent.column().value(),
            byEvent.cardType().kind().value(), null, null,
            binding.eventStarts().stream().map(EventStartResponse::of)
                .toList());
      };
    }
  }

  /**
   * Um Início por evento da versão do processo: o nó, o nome dele no
   * desenho, o evento ({@code timer}, {@code signal} ou {@code message}) e o
   * nome da mensagem ou do sinal, que falta no tempo.
   */
  public record EventStartResponse(String nodeId, String name,
      @Schema(enumeration = {
          "timer", "signal", "message"}) String kind,
      @JsonInclude(JsonInclude.Include.NON_NULL) String eventName) {

    static EventStartResponse of(ProcessStart start) {
      return new EventStartResponse(start.nodeId(), start.name(),
          start.kind().value(), start.eventName().orElse(null));
    }
  }

  public record MilestoneResponse(String milestone, String columnId) {
  }

  /**
   * As ocorrências do vínculo que não viraram cartão: quantas esperam vaga na
   * coluna e as recusadas, por código, da última para a primeira.
   */
  public record OccurrencesResponse(int waiting,
      List<RefusedOccurrenceResponse> refused) {

    private static final Comparator<BindingOccurrences.Refused> LAST_FIRST = Comparator
        .comparing(BindingOccurrences.Refused::lastAt).reversed()
        .thenComparing(BindingOccurrences.Refused::code);

    static OccurrencesResponse of(BindingOccurrences occurrences) {
      if (occurrences.isEmpty()) {
        return null;
      }
      return new OccurrencesResponse(occurrences.waiting(),
          occurrences.refused().stream().sorted(LAST_FIRST)
              .map(RefusedOccurrenceResponse::of).toList());
    }
  }

  /** O código da recusa, quantas houve com ele e quando foi a última. */
  public record RefusedOccurrenceResponse(String code, int count,
      String lastAt) {

    static RefusedOccurrenceResponse of(BindingOccurrences.Refused refused) {
      return new RefusedOccurrenceResponse(refused.code(), refused.count(),
          refused.lastAt().toString());
    }
  }

  static BindingResponse of(BoardBindingVersion binding) {
    return of(binding, BindingOccurrences.none());
  }

  static BindingResponse of(BoardBindingVersion binding,
      BindingOccurrences occurrences) {
    BindingTerms terms = binding.terms();
    List<MilestoneResponse> milestones = new ArrayList<>();
    for (MilestoneColumn target : terms.milestones()) {
      milestones.add(new MilestoneResponse(target.milestone(),
          target.column().value()));
    }
    return new BindingResponse(binding.key().value(), binding.version(),
        TriggerResponse.of(binding), terms.process().processId(),
        terms.process().number(), milestones,
        terms.guarded().stream().map(ColumnId::value).toList(),
        terms.manualChanges().value(), terms.atCapacity().value(),
        binding.activatedBy(), binding.activatedAt().toString(),
        binding.active(), OccurrencesResponse.of(occurrences));
  }
}
