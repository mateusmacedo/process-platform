package dev.processplatform.board.adapters.in.rest;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.TestAutomation;
import dev.processplatform.board.core.domain.model.AutomationSample;

/** O corpo do teste a seco: um evento de exemplo e o cartão dele. */
@Schema(description = "Um evento de exemplo para o teste a seco; nada é"
    + " gravado")
public record AutomationTestBody(String type, Integer version,
    SampleCardBody card,
    @Schema(description = "O instante do evento, em ISO-8601 com UTC, como"
        + " 2026-12-17T12:00:00Z; só existe na agenda") String instant,
    @Schema(description = "A causa do fechamento do processo, como completed;"
        + " só existe no run.closed") String cause) {

  public AutomationTestBody(String type, Integer version,
      SampleCardBody card) {
    this(type, version, card, null, null);
  }

  @Schema(description = "O cartão do evento de exemplo")
  public record SampleCardBody(String id, String column, String assignee,
      String parent, String due, List<String> labels,
      Map<String, String> fields,
      @Schema(description = "O título do cartão, para a condição") String title,
      @Schema(description = "Os filhos do pai, com o próprio cartão; zero sem"
          + " pai") Integer siblingsTotal,
      @Schema(description = "Os irmãos na coluna de conclusão; não passa do"
          + " total") Integer siblingsDone) {

    public SampleCardBody(String id, String column, String assignee,
        String parent, String due, List<String> labels,
        Map<String, String> fields) {
      this(id, column, assignee, parent, due, labels, fields, null, null,
          null);
    }
  }

  AutomationSample toSample() {
    if (type == null || version == null || card == null || card.id() == null
        || card.column() == null) {
      throw BoardError.invalidInput("O evento de exemplo precisa de type,"
          + " version, card.id e card.column.");
    }
    int siblingsTotal = orZero(card.siblingsTotal());
    int siblingsDone = orZero(card.siblingsDone());
    if (siblingsTotal < 0 || siblingsDone < 0 || siblingsDone > siblingsTotal) {
      throw BoardError.invalidInput("As contagens de irmãos não podem ser"
          + " negativas, e os concluídos não passam do total.");
    }
    return new AutomationSample(type, version,
        new AutomationSample.Card(card.id(), card.column(),
            orEmpty(card.assignee()), orEmpty(card.parent()),
            orEmpty(card.due()),
            card.labels() == null ? List.of() : card.labels(),
            card.fields() == null ? Map.of() : card.fields(),
            siblingsTotal, siblingsDone, orEmpty(card.title())),
        Optional.ofNullable(cause).filter(value -> !value.isBlank()),
        parseInstant(instant));
  }

  private static Optional<Instant> parseInstant(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Instant.parse(value));
    } catch (DateTimeParseException error) {
      throw BoardError.invalidInput("O instante precisa ser ISO-8601 em UTC,"
          + " como 2026-12-17T12:00:00Z.");
    }
  }

  private static int orZero(Integer value) {
    return Optional.ofNullable(value).orElse(0);
  }

  private static String orEmpty(String value) {
    return Optional.ofNullable(value).orElse("");
  }

  /** O resultado do teste: se a automação rodaria, o motivo e o plano. */
  @Schema(description = "O resultado do teste a seco")
  public record AutomationRunResponse(boolean wouldRun, String reason,
      List<PlannedActionBody> plan) {

    static AutomationRunResponse of(TestAutomation.Run run) {
      return new AutomationRunResponse(run.wouldRun(),
          run.reason().orElse(null),
          run.plan().stream().map(PlannedActionBody::of).toList());
    }
  }

  public record PlannedActionBody(int index, String kind) {

    static PlannedActionBody of(TestAutomation.PlannedAction action) {
      return new PlannedActionBody(action.index(), action.kind());
    }
  }
}
