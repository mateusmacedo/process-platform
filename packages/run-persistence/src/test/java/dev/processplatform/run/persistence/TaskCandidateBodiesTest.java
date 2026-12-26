package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.domain.model.CandidateGap;
import dev.processplatform.run.core.domain.model.RunFact.CandidatesUnresolved;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;

/** A quem a tarefa é oferecida, na mensagem e na entrada de retomada. */
class TaskCandidateBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String CANDIDATES = "candidates";

  private static TaskDispatched dispatched(
      Optional<TaskCandidates> candidates) {
    TaskForm form = new TaskForm(StepKind.HUMAN_TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of());
    return new TaskDispatched(RunSamples.occurrence("system", "evt-1"),
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "check",
        "Conferir", form, Optional.empty(), Optional.empty(), candidates);
  }

  private static JsonNode bodyOf(Optional<TaskCandidates> candidates)
      throws JsonProcessingException {
    return JSON.readTree(EventBodies.of(dispatched(candidates)));
  }

  private static ResumeEntry entry(StepCandidates candidates) {
    return new ResumeEntry("check", "token-1", 2, List.of(), Map.of(),
        Map.of(), null, Instant.parse("2026-12-30T12:00:00Z"), null, Map.of(),
        List.of(), candidates);
  }

  static List<StepCandidates> candidatesOfAResumedTask() {
    return List.of(new StepCandidates(List.of()),
        new StepCandidates(Arrays.stream(StepCandidate.Kind.values())
            .map(kind -> kind == StepCandidate.Kind.CARD_ASSIGNEE
                ? StepCandidate.CARD_ASSIGNEE
                : new StepCandidate(kind, "x-1"))
            .toList()));
  }

  @Test
  void writesTheCandidatesInOrder() throws JsonProcessingException {
    JsonNode body = bodyOf(Optional.of(new TaskCandidates(
        List.of(new TaskCandidate(TaskCandidate.Kind.PERSON, "p-1"),
            new TaskCandidate(TaskCandidate.Kind.UNIT, "u-1")))));

    assertEquals(JSON.readTree("""
        [{"kind":"person","id":"p-1"},{"kind":"unit","id":"u-1"}]"""),
        body.get(CANDIDATES));
  }

  @Test
  void writesTheEmptyListOfTheTaskOfNobody() throws JsonProcessingException {
    assertEquals(JSON.createArrayNode(),
        bodyOf(Optional.of(new TaskCandidates(List.of()))).get(CANDIDATES));
  }

  @Test
  void writesWhatEachCandidateLacked() throws JsonProcessingException {
    CandidatesUnresolved fact = new CandidatesUnresolved(
        RunSamples.occurrence("system", "evt-1"), "token-1", "check",
        "Conferir",
        List.of(
            new CandidateGap(1, TaskCandidate.Kind.PERSON,
                CandidateGap.Reason.QUERY_FAILED),
            new CandidateGap(3, TaskCandidate.Kind.UNIT,
                CandidateGap.Reason.OVER_LIMIT)));

    assertEquals("run.candidates-unresolved.v1", fact.type());
    assertEquals(JSON.readTree("""
        {"runId":"r-1","activationId":"token-1","step":"check",
        "stepName":"Conferir","gaps":[
        {"position":1,"kind":"person","reason":"query_failed"},
        {"position":3,"kind":"unit","reason":"over_limit"}]}"""),
        JSON.readTree(EventBodies.of(fact)));
  }

  @Test
  void leavesTheListOutOfTheTaskThatDoesNotUseIt()
      throws JsonProcessingException {
    assertFalse(bodyOf(Optional.empty()).has(CANDIDATES));
  }

  @Test
  void theTimelineKeepsTheCandidates() throws JsonProcessingException {
    TaskDispatched nobody = dispatched(
        Optional.of(new TaskCandidates(List.of())));

    assertEquals(JSON.createArrayNode(),
        JSON.readTree(TaskBriefingBodies.forTimeline(nobody))
            .get(CANDIDATES));
  }

  @ParameterizedTest
  @NullSource
  @MethodSource("candidatesOfAResumedTask")
  void readsBackTheCandidatesOfTheResumeEntry(StepCandidates candidates) {
    ResumeEntry entry = entry(candidates);

    assertEquals(entry,
        MigrationVerdicts.resumeOf(MigrationVerdicts.resume(entry)));
  }

  @Test
  void anEntryStoredBeforeTheCandidatesHasNone() {
    String stored = MigrationVerdicts.resume(entry(null))
        .replace(",\"candidates\":null", "");

    assertFalse(stored.contains(CANDIDATES));
    assertEquals(entry(null), MigrationVerdicts.resumeOf(stored));
  }
}
