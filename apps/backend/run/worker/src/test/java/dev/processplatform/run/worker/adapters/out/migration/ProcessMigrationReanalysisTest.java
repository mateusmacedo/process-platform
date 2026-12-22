package dev.processplatform.run.worker.adapters.out.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StepAssignee;

class ProcessMigrationReanalysisTest {

  @Test
  void readsThePersonOfTheDispatchedTask() {
    assertEquals(Optional.of(new StepAssignee(StepAssignee.Kind.PERSON, "p-9")),
        ProcessMigrationReanalysis.assigneeIn(
            "{\"assignee\":{\"kind\":\"person\",\"id\":\"p-9\"}}"));
  }

  @Test
  void readsACardAssigneeWithoutAnId() {
    assertEquals(Optional.of(StepAssignee.CARD_ASSIGNEE),
        ProcessMigrationReanalysis.assigneeIn(
            "{\"assignee\":{\"kind\":\"card-assignee\",\"id\":null}}"));
  }

  @Test
  void aDispatchWithoutAnAssigneeHasNone() {
    assertEquals(Optional.empty(), ProcessMigrationReanalysis.assigneeIn("{}"));
  }

  @Test
  void aNullAssigneeHasNone() {
    assertEquals(Optional.empty(),
        ProcessMigrationReanalysis.assigneeIn("{\"assignee\":null}"));
  }

  @Test
  void aCardAssigneeWithoutAnyIdHasNoId() {
    assertEquals(Optional.of(StepAssignee.CARD_ASSIGNEE),
        ProcessMigrationReanalysis.assigneeIn(
            "{\"assignee\":{\"kind\":\"card-assignee\"}}"));
  }

  @Test
  void anUnknownKindHasNone() {
    assertEquals(Optional.empty(), ProcessMigrationReanalysis.assigneeIn(
        "{\"assignee\":{\"kind\":\"alguem\",\"id\":\"p-9\"}}"));
  }

  @Test
  void anUnreadableBodyHasNone() {
    assertEquals(Optional.empty(),
        ProcessMigrationReanalysis.assigneeIn("não é json"));
  }
}
