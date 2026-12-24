package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.CREDIT_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.STOCK_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CaughtByCallerTest {

  @Test
  void keepsTheCodesOnceInAStableOrderAndImmutable() {
    List<String> given = new ArrayList<>(List.of("b", "a", "b"));

    CaughtByCaller caught = new CaughtByCaller(false, given);
    given.add("c");

    assertEquals(List.of("a", "b"), caught.codes());
    assertThrows(UnsupportedOperationException.class,
        () -> caught.codes().add("c"));
    assertEquals(List.of(), new CaughtByCaller(false, null).codes());
  }

  @Test
  void catchesTheListedCodeOrAnyOne() {
    CaughtByCaller listed = new CaughtByCaller(false, List.of("a"));

    assertTrue(listed.catches("a"));
    assertFalse(listed.catches("b"));
    assertFalse(listed.catches(null));
    assertTrue(new CaughtByCaller(true, List.of()).catches(null));
    assertFalse(CaughtByCaller.NONE.catches("a"));
  }

  @Test
  void takesTheBoundariesOfTheCallingStep() {
    RunLevel plan = RunGraphs.plan(guarded(called(),
        catching("b", "sp", "estoque"), catching("c", "sp", "credito")));

    assertEquals(
        new CaughtByCaller(false, List.of(STOCK_CODE, CREDIT_CODE)),
        CaughtByCaller.around(plan, "sp"));
  }

  @Test
  void takesTheBoundaryWithoutCodeAsAnyError() {
    RunLevel plan = RunGraphs
        .plan(guarded(called(), catching("g", "sp", null)));

    assertTrue(CaughtByCaller.around(plan, "sp").anyCode());
  }

  @Test
  void takesTheBoundariesOfTheSubprocessAroundTheCallingStep() {
    RunLevel plan = RunGraphs.plan(guarded(wrapping(called()),
        catching("b", "outer", "credito")));

    assertEquals(new CaughtByCaller(false, List.of(CREDIT_CODE)),
        CaughtByCaller.around(plan, "outer/sp"));
  }

  @Test
  void catchesNothingWithoutBoundary() {
    RunLevel plan = RunGraphs.plan(guarded(called()));

    assertEquals(CaughtByCaller.NONE, CaughtByCaller.around(plan, "sp"));
  }

  @Test
  void addsWhatTheCallerOfACalledPlanCatches() {
    RunLevel plan = RunGraphs
        .plan(guarded(called(), catching("b", "sp", "estoque")))
        .asCalled(new CaughtByCaller(false, List.of(CREDIT_CODE)));
    RunLevel any = RunGraphs.plan(guarded(called()))
        .asCalled(new CaughtByCaller(true, List.of()));

    assertEquals(
        new CaughtByCaller(false, List.of(STOCK_CODE, CREDIT_CODE)),
        CaughtByCaller.around(plan, "sp"));
    assertTrue(CaughtByCaller.around(any, "sp").anyCode());
  }

  private static Node called() {
    return InterpreterChildRunsTest.called();
  }

  private static Node wrapping(Node inner) {
    return RunGraphs.subprocess("outer",
        graph(List.of(node("os", NodeKind.START), inner),
            List.of(link("os", inner.id()))));
  }
}
