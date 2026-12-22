package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.ChainLink;

class ActivityEntryResponseTest {

  private static final Instant AT = Instant.parse("2026-12-06T12:00:00Z");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Test
  void mapsTheIdAndTheNameOfTheAutomationThatMadeTheFact() {
    ChainLink link = new ChainLink(1, "auto-1", "Mover ao fazer", "e-0");
    CardActivity fact = activity(Optional.of(link));

    ActivityEntryResponse response = ActivityEntryResponse.of(fact);

    assertEquals("auto-1", response.automation().id());
    assertEquals("Mover ao fazer", response.automation().name());
  }

  @Test
  void leavesTheAutomationNullOnAPersonFact() {
    CardActivity fact = activity(Optional.empty());

    ActivityEntryResponse response = ActivityEntryResponse.of(fact);

    assertNull(response.automation());
  }

  @Test
  void writesTheAutomationWithItsIdAndNameWhenThereIsOne() {
    ChainLink link = new ChainLink(1, "auto-1", "Mover ao fazer", "e-0");
    CardActivity fact = activity(Optional.of(link));

    JsonNode json = MAPPER.valueToTree(ActivityEntryResponse.of(fact));

    assertEquals("auto-1", json.at("/automation/id").asText());
    assertEquals("Mover ao fazer", json.at("/automation/name").asText());
  }

  @Test
  void omitsTheAutomationKeyOnAPersonFact() {
    CardActivity fact = activity(Optional.empty());

    JsonNode json = MAPPER.valueToTree(ActivityEntryResponse.of(fact));

    assertFalse(json.has("automation"));
  }

  private static CardActivity activity(Optional<ChainLink> automation) {
    return new CardActivity("e-1", "card.moved.v1", "p-1", AT, "req-1",
        Optional.empty(), "{}", automation);
  }
}
