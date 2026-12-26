package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.StepCandidate.Kind;

class CandidateTest {

  @ParameterizedTest
  @EnumSource(value = Kind.class, names = "CARD_ASSIGNEE",
      mode = EnumSource.Mode.EXCLUDE)
  void interpretsEachKindThatTakesAnId(Kind kind) {
    Candidate candidate = new Candidate(kind.value(), " x-1 ");

    assertTrue(candidate.isValid());
    assertEquals(new StepCandidate(kind, "x-1"), candidate.interpreted());
  }

  @Test
  void interpretsTheCardAssignee() {
    assertSame(StepCandidate.CARD_ASSIGNEE,
        new Candidate("card-assignee", null).interpreted());
    assertNull(StepCandidate.CARD_ASSIGNEE.id());
  }

  @Test
  void aCandidateOutOfTheKnownShapesIsNotValid() {
    assertInvalid(new Candidate("anyone", null));
    assertInvalid(new Candidate("team", "t-1"));
    assertInvalid(new Candidate("group", null));
    assertInvalid(new Candidate("unit", "  "));
    assertInvalid(new Candidate("card-assignee", "p-1"));
  }

  @Test
  void interpretsTheExpressionInPlaceOfTheIdAndTheUnitOfAPerson() {
    Candidate candidate = new Candidate("position", null, " a.b ", " c.d ");

    assertEquals(new StepCandidate(Kind.POSITION, null, "a.b", "c.d"),
        candidate.interpreted());
    assertFalse(candidate.interpreted().hasFixedId());
    assertFalse(new Candidate("group", "g-1", null, "c.d").interpreted()
        .hasFixedId());
    assertTrue(new Candidate("group", "g-1").interpreted().hasFixedId());
  }

  @Test
  void refusesTheIdWithTheExpressionAndTheBlankOnes() {
    assertInvalid(new Candidate("group", "g-1", "a.b", null));
    assertInvalid(new Candidate("group", " ", "a.b", null));
    assertInvalid(new Candidate("group", null, " ", null));
    assertInvalid(new Candidate("group", "g-1", null, " "));
    assertInvalid(new Candidate("card-assignee", null, "a.b", null));
    assertInvalid(new Candidate("card-assignee", null, null, "a.b"));
  }

  @Test
  void theCandidatesNeedTheDirectoryWhenOneOfThemIsCalculated() {
    Candidate fixed = new Candidate("group", "g-1");

    assertFalse(StepCandidates.of(List.of(fixed)).needDirectory());
    assertTrue(StepCandidates
        .of(List.of(fixed, new Candidate("person", null, "a.b", null)))
        .needDirectory());
  }

  @Test
  void theInterpretedCandidateKeepsItsShape() {
    assertThrows(NullPointerException.class, () -> new Candidate(null, "r-1"));
    assertThrows(IllegalArgumentException.class,
        () -> new StepCandidate(Kind.GROUP, null));
    assertThrows(IllegalArgumentException.class,
        () -> new StepCandidate(Kind.CARD_ASSIGNEE, "p-1"));
    assertThrows(IllegalArgumentException.class,
        () -> new StepCandidate(Kind.GROUP, "g-1", "a.b", null));
  }

  @Test
  void eachShapeNamesItsValueAsTheDocumentWrites() {
    assertEquals(Optional.of(Kind.POSITION), Kind.fromValue("position"));
    assertEquals(Optional.empty(), Kind.fromValue("anyone"));
  }

  @Test
  void theCandidatesOfTheStepAreTheOnesThatServeWithoutRepetition() {
    StepCandidates candidates = StepCandidates
        .of(List.of(new Candidate("group", "g-1"), new Candidate("team", "x"),
            new Candidate("card-assignee", null),
            new Candidate("group", " g-1 ")));

    assertEquals(List.of(new StepCandidate(Kind.GROUP, "g-1"),
        StepCandidate.CARD_ASSIGNEE), candidates.all());
  }

  private static void assertInvalid(Candidate candidate) {
    assertFalse(candidate.isValid(), candidate.toString());
    assertNull(candidate.interpreted(), candidate.toString());
  }
}
