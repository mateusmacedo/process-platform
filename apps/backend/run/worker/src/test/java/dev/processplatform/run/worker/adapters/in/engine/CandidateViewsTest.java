package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidate.Kind;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * Os candidatos da tarefa aberta: a resolução, o que fica no histórico e a
 * passagem para o núcleo do serviço.
 */
class CandidateViewsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final AssigneeView BUYERS = new AssigneeView("role", "r-1");
  private static final StepOpened OPENED = new StepOpened("token-1", "h",
      "Conferir",
      new FormView("human-task", "complete", List.of(), List.of(), List.of(),
          Map.of(), null, null, null),
      BUYERS, "2026-12-30T12:00:00Z");

  private static StepOpened offered(String cardAssignee,
      StepCandidate... candidates) {
    return CandidateViews.offered(OPENED,
        new StepCandidates(List.of(candidates)), cardAssignee);
  }

  private static Optional<TaskCandidates> translated(StepOpened opened) {
    return assertInstanceOf(InterpreterEffect.StepOpened.class,
        EffectTranslation.effectsOf(List.of(opened)).get(0)).candidates();
  }

  @Test
  void theStepWithoutCandidatesStaysAsItWas() {
    assertSame(OPENED, CandidateViews.offered(OPENED, null, "p-ana"));
    assertNull(OPENED.candidates());
  }

  @Test
  void theCandidatesTakeThePlaceOfTheAssignee() {
    StepOpened offered = offered(null, new StepCandidate(Kind.PERSON, "p-1"),
        new StepCandidate(Kind.UNIT, "u-1"));

    assertNull(offered.assignee());
    assertEquals(List.of(new AssigneeView("person", "p-1"),
        new AssigneeView("unit", "u-1")), offered.candidates());
    assertEquals(OPENED.dueAt(), offered.dueAt());
    assertEquals(OPENED.form(), offered.form());
  }

  @Test
  void theAssigneeOfTheCardBecomesThePersonWithoutRepeatingThem() {
    StepOpened offered = offered("p-1", StepCandidate.CARD_ASSIGNEE,
        new StepCandidate(Kind.PERSON, "p-1"),
        new StepCandidate(Kind.GROUP, "g-1"));

    assertEquals(List.of(new AssigneeView("person", "p-1"),
        new AssigneeView("group", "g-1")), offered.candidates());
  }

  @Test
  void theCardWithoutAnAssigneeLeavesTheOthersOrNobody() {
    assertEquals(List.of(new AssigneeView("group", "g-1")),
        offered(null, StepCandidate.CARD_ASSIGNEE,
            new StepCandidate(Kind.GROUP, "g-1")).candidates());
    assertEquals(List.of(),
        offered(null, StepCandidate.CARD_ASSIGNEE).candidates());
  }

  @Test
  void theHistoryTellsNobodyFromTheStepWithoutCandidates()
      throws JsonProcessingException {
    StepOpened nobody = offered(null, StepCandidate.CARD_ASSIGNEE);
    String without = JSON.writeValueAsString(OPENED);
    String empty = JSON.writeValueAsString(nobody);

    assertFalse(without.contains("candidates"));
    assertTrue(empty.contains("\"candidates\":[]"));
    assertEquals(OPENED, JSON.readValue(without, StepOpened.class));
    assertEquals(nobody, JSON.readValue(empty, StepOpened.class));
  }

  @Test
  void theCoreReceivesNobodyAndTheStepWithoutCandidatesAsDifferent() {
    assertEquals(Optional.empty(), translated(OPENED));
    assertEquals(Optional.of(new TaskCandidates(List.of())),
        translated(offered(null)));
  }

  @Test
  void theCoreReceivesACandidateOfEachKind() {
    List<TaskCandidate> expected = Arrays.stream(TaskCandidate.Kind.values())
        .map(kind -> new TaskCandidate(kind, "x-1")).toList();
    StepCandidate[] drawn = Arrays.stream(Kind.values())
        .filter(kind -> kind != Kind.CARD_ASSIGNEE)
        .map(kind -> new StepCandidate(kind, "x-1"))
        .toArray(StepCandidate[]::new);

    assertEquals(Optional.of(new TaskCandidates(expected)),
        translated(offered(null, drawn)));
  }
}
