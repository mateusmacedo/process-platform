package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;

class LoggedHiddenChangesTest {

  private final List<String> measures = new ArrayList<>();

  @Test
  void measuresHowManyChangesWereLeftOutWithoutThePerson() throws Exception {
    new LoggedHiddenChanges(
        new MetricLines("task", MockedDynamo.CLOCK, measures::add))
        .hidden(WORKSPACE, 3);

    JsonNode measure = new ObjectMapper().readTree(measures.getFirst());
    assertEquals(3, measure.path("HiddenChanges").asInt());
    assertEquals("task", measure.path("Service").asText());
  }
}
