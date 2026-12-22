package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.board.adapters.in.rest.AutomationTestBody.SampleCardBody;
import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.AutomationSample;

class AutomationTestBodyTest {

  private static final SampleCardBody CARD = new SampleCardBody("c-1",
      "c-todo", null, null, null, null, null);

  static Stream<Arguments> incompleteSamples() {
    return Stream.of(
        Arguments.of(new AutomationTestBody(null, 1, CARD)),
        Arguments.of(new AutomationTestBody("card.moved", null, CARD)),
        Arguments.of(new AutomationTestBody("card.moved", 1, null)),
        Arguments.of(new AutomationTestBody("card.moved", 1,
            new SampleCardBody(null, "c-todo", null, null, null, null, null))),
        Arguments.of(new AutomationTestBody("card.moved", 1,
            new SampleCardBody("c-1", null, null, null, null, null, null))));
  }

  @ParameterizedTest
  @MethodSource("incompleteSamples")
  void refusesASampleWithoutTypeVersionCardIdOrColumnWithInvalidInput(
      AutomationTestBody body) {
    BoardError error = assertThrows(BoardError.class, body::toSample);

    assertEquals(BoardError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void fillsTheOptionalCardFieldsWithEmptyValuesWhenTheyAreOmitted() {
    AutomationSample sample = new AutomationTestBody("card.moved", 1, CARD)
        .toSample();

    assertEquals(new AutomationSample("card.moved", 1,
        new AutomationSample.Card("c-1", "c-todo", "", "", "", List.of(),
            Map.of())),
        sample);
  }

  @Test
  void keepsTheOptionalCardFieldsWhenTheyAreGiven() {
    SampleCardBody card = new SampleCardBody("c-1", "c-todo", "p-ana",
        "c-pai", "2026-12-31", List.of("urgente"),
        Map.of("prioridade", "alta"));

    AutomationSample sample = new AutomationTestBody("card.moved", 2, card)
        .toSample();

    assertEquals(new AutomationSample("card.moved", 2,
        new AutomationSample.Card("c-1", "c-todo", "p-ana", "c-pai",
            "2026-12-31", List.of("urgente"),
            Map.of("prioridade", "alta"))),
        sample);
  }

  @Test
  void carriesTheTitleSiblingCountsInstantAndCauseToTheSample() {
    SampleCardBody card = new SampleCardBody("c-1", "c-todo", "", "c-pai", "",
        List.of(), Map.of(), "Caixas", 3, 2);
    AutomationSample sample = new AutomationTestBody("run.closed", 1, card,
        "2026-12-17T12:00:00Z", "completed").toSample();
    assertEquals("Caixas", sample.card().title());
    assertEquals(3, sample.card().siblingsTotal());
    assertEquals(2, sample.card().siblingsConcluded());
    assertEquals(Optional.of(Instant.parse("2026-12-17T12:00:00Z")),
        sample.scheduledAt());
    assertEquals(Optional.of("completed"), sample.cause());
  }

  @Test
  void leavesTheSiblingCountsAtZeroAndTheInstantEmptyWhenTheyAreOmitted() {
    AutomationSample sample = new AutomationTestBody("card.moved", 1, CARD)
        .toSample();
    assertEquals(0, sample.card().siblingsTotal());
    assertEquals(0, sample.card().siblingsConcluded());
    assertEquals(Optional.empty(), sample.scheduledAt());
    assertEquals(Optional.empty(), sample.cause());
  }

  @Test
  void refusesAnInstantThatIsNotIso8601InUtcWithInvalidInput() {
    AutomationTestBody body = new AutomationTestBody("schedule", 1, CARD,
        "17/12/2026 12:00", null);
    BoardError error = assertThrows(BoardError.class, body::toSample);
    assertEquals(BoardError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesNegativeSiblingCountsAndDoneAboveTheTotalWithInvalidInput() {
    SampleCardBody negative = new SampleCardBody("c-1", "c-todo", null, null,
        null, null, null, null, -1, 0);
    SampleCardBody doneAboveTotal = new SampleCardBody("c-1", "c-todo", null,
        null, null, null, null, null, 2, 3);
    for (SampleCardBody card : List.of(negative, doneAboveTotal)) {
      AutomationTestBody body = new AutomationTestBody("card.moved", 1, card);
      BoardError error = assertThrows(BoardError.class, body::toSample);
      assertEquals(BoardError.Code.INVALID_INPUT, error.code());
    }
  }
}
