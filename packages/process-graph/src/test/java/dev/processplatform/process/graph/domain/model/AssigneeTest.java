package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class AssigneeTest {

  @Test
  void interpretsARoleAPersonAndTheCardAssignee() {
    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-1"),
        new Assignee("role", " r-1 ").interpreted());
    assertEquals(new StepAssignee(StepAssignee.Kind.PERSON, "p-1"),
        new Assignee("person", "p-1").interpreted());
    assertSame(StepAssignee.CARD_ASSIGNEE,
        new Assignee("card-assignee", null).interpreted());
    assertTrue(new Assignee("person", "p-1").isValid());
  }

  @Test
  void anAssigneeOutOfTheThreeShapesIsNotValid() {
    assertInvalid(new Assignee("group", "g-1"));
    assertInvalid(new Assignee("role", null));
    assertInvalid(new Assignee("role", "  "));
    assertInvalid(new Assignee("person", ""));
    assertInvalid(new Assignee("card-assignee", "p-1"));
    assertInvalid(new Assignee("card-assignee", ""));
  }

  @Test
  void theInterpretedAssigneeKeepsItsShape() {
    assertThrows(NullPointerException.class,
        () -> new Assignee(null, "r-1"));
    assertThrows(IllegalArgumentException.class,
        () -> new StepAssignee(StepAssignee.Kind.ROLE, null));
    assertThrows(IllegalArgumentException.class,
        () -> new StepAssignee(StepAssignee.Kind.PERSON, " "));
    assertThrows(IllegalArgumentException.class,
        () -> new StepAssignee(StepAssignee.Kind.CARD_ASSIGNEE, "p-1"));
    assertNull(StepAssignee.CARD_ASSIGNEE.id());
  }

  @Test
  void eachShapeNamesItsValueAsTheDocumentWrites() {
    assertEquals("card-assignee", StepAssignee.Kind.CARD_ASSIGNEE.value());
    assertEquals(Optional.of(StepAssignee.Kind.PERSON),
        StepAssignee.Kind.fromValue("person"));
    assertEquals(Optional.empty(), StepAssignee.Kind.fromValue("group"));
  }

  private static void assertInvalid(Assignee assignee) {
    assertFalse(assignee.isValid(), assignee.toString());
    assertNull(assignee.interpreted(), assignee.toString());
  }
}
