package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.atMost;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.process.graph.domain.model.StepRepetition.Origin;

/** A repetição que o desenho escreve e a forma já interpretada. */
class RepetitionTest {

  @Test
  void theParallelWithoutALimitOpensAllAtOnce() {
    Repetition written = until(perItem(PARALLEL, " etapas.pedido.itens "),
        " repeticao.concluidas >= 2 ");

    assertTrue(written.isValid());
    assertEquals(
        new StepRepetition(Mode.PARALLEL, StepRepetition.MAX_INSTANCES,
            Origin.LIST, "etapas.pedido.itens", "repeticao.concluidas >= 2"),
        written.interpreted());
  }

  @Test
  void theParallelWithALimitKeepsIt() {
    assertEquals(new StepRepetition(Mode.PARALLEL, 3, Origin.COUNT, "5", null),
        atMost(times(PARALLEL, "5"), 3).interpreted());
  }

  @Test
  void theSequentialOpensOneAtATimeWhateverTheLimit() {
    assertEquals(
        new StepRepetition(Mode.SEQUENTIAL, 1, Origin.COUNT, "5", null),
        atMost(times(SEQUENTIAL, "5"), 3).interpreted());
  }

  @Test
  void theOneOfTheCandidatesIgnoresTheExpression() {
    Repetition written = new Repetition(PARALLEL, null,
        new Repetition.Source("candidates", "3"), "  ");

    assertEquals(
        new StepRepetition(Mode.PARALLEL, StepRepetition.MAX_INSTANCES,
            Origin.CANDIDATES, null, null),
        written.interpreted());
    assertTrue(perCandidate(SEQUENTIAL).isValid());
  }

  @Test
  void anUnknownModeOrOriginIsNotValid() {
    assertNull(times("random", "3").interpreted());
    assertNull(new Repetition(PARALLEL, null,
        new Repetition.Source("cards", "3"), null).interpreted());
  }

  @Test
  void theListAndTheNumberNeedTheirExpression() {
    assertFalse(perItem(PARALLEL, null).isValid());
    assertFalse(times(PARALLEL, "  ").isValid());
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1, 1.5, 101})
  void theLimitIsAnIntegerFromOneToOneHundred(double limit) {
    Repetition written = atMost(times(PARALLEL, "3"), limit);

    assertFalse(written.hasValidConcurrency());
    assertFalse(written.isValid());
  }

  @Test
  void theModeAndTheOriginAlwaysExist() {
    Repetition.Source source = new Repetition.Source("count", "3");

    assertThrows(NullPointerException.class,
        () -> new Repetition(null, null, source, null));
    assertThrows(NullPointerException.class,
        () -> new Repetition(PARALLEL, null, null, null));
    assertThrows(NullPointerException.class,
        () -> new Repetition.Source(null, "3"));
  }

  @Test
  void eachModeAndOriginNamesItsValueAsTheDocumentWrites() {
    assertEquals(PARALLEL, Mode.PARALLEL.value());
    assertEquals(Optional.of(Mode.SEQUENTIAL), Mode.fromValue(SEQUENTIAL));
    assertEquals("candidates", Origin.CANDIDATES.value());
    assertEquals(Optional.empty(), Origin.fromValue("cards"));
  }
}
