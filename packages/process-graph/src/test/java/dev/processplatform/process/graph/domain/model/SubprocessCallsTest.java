package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.nested;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class SubprocessCallsTest {

  private static final CalledProcess CALLED = new CalledProcess("process-2",
      "Pagamento", 3);

  @Test
  void measuresTheDepthOfNestedSubprocesses() {
    assertEquals(0, SubprocessCalls.depthOf(Graph.empty()));
    assertEquals(4, SubprocessCalls.depthOf(nested(4)));
  }

  @Test
  void listsTheCalledVersionsAtAnyLevelOnce() {
    Node inner = node("q", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    Node outer = node("p", NodeKind.SUBPROCESS).with(NodeField.CALLED, CALLED)
        .with(NodeField.PROCESS, Graph.of(List.of(inner), List.of()));

    assertEquals(List.of(CALLED.ref()),
        SubprocessCalls.calledIn(around(outer)));
  }
}
