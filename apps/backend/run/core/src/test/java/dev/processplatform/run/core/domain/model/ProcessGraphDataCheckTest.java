package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.Semantics;

class ProcessGraphDataCheckTest {

  private static final RunLevel FORM = RunLevel.of(MigrationTestGraphs.form(),
      PublishedGraphs.none(), Semantics.CURRENT);

  private static Optional<MigrationBlock> refusalWith(
      Map<String, Object> values) {
    ResumeEntry entry = new ResumeEntry("t1", "token-1", 2, List.of(),
        Map.of("t1", new RunStepData(values, null, null, Map.of())), Map.of(),
        null, null, null);
    return new ProcessGraphDataCheck().refusal(FORM, entry);
  }

  @Test
  void aValueThatFitsTheTargetFieldIsAccepted() {
    assertTrue(refusalWith(Map.of("q", 3)).isEmpty());
  }

  @Test
  void aValueThatDoesNotFitIsDataInvalid() {
    assertEquals(Optional.of(MigrationBlock.DATA_INVALID),
        refusalWith(Map.of("q", "não é número")));
  }

  @Test
  void aRequiredFieldWithoutValueIsDataMissing() {
    assertEquals(Optional.of(MigrationBlock.DATA_MISSING),
        refusalWith(Map.of("outro", 1)));
  }
}
