package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.NodeField;

class ValidationIssueTest {

  @Test
  void keysANodeItemAsTheScreenFindsIt() {
    ValidationIssue issue = ValidationIssue.ofNodeItem("rule-missing", "d",
        "b", "d: falta.");

    assertEquals("rule-missing:d:b", issue.key());
    assertEquals("rule-missing", issue.code());
    assertEquals("d", issue.nodeId());
    assertEquals("b", issue.itemId());
  }

  @Test
  void keepsTheOldKeyOrderOfTheEditorWhereItIsUsed() {
    ValidationIssue issue = ValidationIssue.ofItemOfNode("unnamed-field", "f",
        "h", "h: sem nome.");

    assertEquals("unnamed-field:f:h", issue.key());
    assertEquals("h", issue.nodeId());
    assertEquals("f", issue.itemId());
  }

  @Test
  void targetsTheProcessAnEdgeOrALane() {
    ValidationIssue process = ValidationIssue.ofProcess("missing-start", "m");
    ValidationIssue edge = ValidationIssue.ofEdge("invalid-edge", "e1", "m");
    ValidationIssue lane = ValidationIssue.ofLane("unnamed-lane", "l1", "m");

    assertEquals("missing-start", process.key());
    assertNull(process.nodeId());
    assertEquals("invalid-edge:e1", edge.key());
    assertEquals("e1", edge.edgeId());
    assertEquals("unnamed-lane:l1", lane.key());
    assertEquals("l1", lane.laneId());
  }

  @Test
  void becomesAWarningAboutAField() {
    ValidationIssue issue = ValidationIssue.ofNode("incomplete-role", "h", "m")
        .warning().about(NodeField.ROLE);

    assertFalse(issue.isError());
    assertEquals(Severity.WARNING, issue.severity());
    assertEquals("role", issue.field());
  }
}
