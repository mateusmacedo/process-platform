package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeKind;

class WaitingStepsTest {

  @ParameterizedTest
  @EnumSource(names = {"TASK", "HUMAN_TASK", "APPROVAL", "WAIT_EVENT",
      "RECEIVE_TASK", "TIMER"})
  void theStepsOfAPersonAndOfTimeWait(NodeKind kind) {
    assertTrue(WaitingSteps.waits(node("a", kind)));
  }

  @ParameterizedTest
  @EnumSource(names = {"START", "END", "MERGE", "LOOP", "AUTOMATED_TASK",
      "PARALLEL_SPLIT", "PARALLEL_JOIN", "SUBPROCESS"})
  void whatThePlatformDoesAloneDoesNotWait(NodeKind kind) {
    assertFalse(WaitingSteps.waits(node("a", kind)));
  }

  @ParameterizedTest
  @EnumSource(names = {"DECISION", "INCLUSIVE_SPLIT"})
  void aChoiceWaitsOnlyWhenAPersonDecides(NodeKind kind) {
    assertTrue(WaitingSteps.waits(node("d", kind)));
    assertFalse(WaitingSteps.waits(automatic(node("d", kind))));
  }

  @Test
  void aSubprocessWaitsWhenEveryPathInsideItWaits() {
    Graph waiting = around(node("t", NodeKind.TASK));
    Graph direct = around(node("a", NodeKind.AUTOMATED_TASK));

    assertTrue(WaitingSteps.waits(subprocess("sp", waiting)));
    assertFalse(WaitingSteps.waits(subprocess("sp", direct)));
    assertTrue(WaitingSteps.waits(subprocess("sp",
        around(subprocess("deeper", waiting)))));
  }

  @Test
  void aSubprocessWithAPathThatAvoidsTheWaitDoesNotWait() {
    Graph inner = graph(
        List.of(node("s", NodeKind.START),
            automatic(node("d", NodeKind.DECISION)),
            node("t", NodeKind.TASK), end("e")),
        List.of(link("s", "d"), link("d", "ask", "t"),
            link("d", "skip", "e"), link("t", "e")));

    assertFalse(WaitingSteps.waits(subprocess("sp", inner)));
  }
}
