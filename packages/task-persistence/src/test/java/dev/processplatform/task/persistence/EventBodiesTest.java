package dev.processplatform.task.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskExpired;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReleased;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;

class EventBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_ANA = TaskSamples.occurrence("p-ana",
      "k-1");

  private static void assertBody(String expected, TaskFact fact)
      throws JsonProcessingException {
    JsonNode wanted = JSON.readTree(expected.replace('\'', '"'));
    assertEquals(wanted, JSON.readTree(EventBodies.of(fact)));
  }

  @Test
  void writesTheOpenedTaskWithItsStep() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','runId':'r-1',"
        + "'activationId':'token-1','cardId':'c-1','boardId':'b-1',"
        + "'processId':'p-buy','processVersion':2,'step':'approve',"
        + "'stepName':'Aprovar','priority':1,'candidateCount':3}",
        new TaskOpened(BY_ANA, "r-1", "token-1", "c-1", "b-1", "p-buy", 2,
            "approve", "Aprovar", 1, 3));
  }

  @Test
  void tellsThatTheOpenedTaskIsOfNobody() throws JsonProcessingException {
    JsonNode body = JSON.readTree(
        EventBodies.of(new TaskOpened(BY_ANA, "r-1", "token-1", "c-1", "b-1",
            "p-buy", 2, "approve", "Aprovar", 1, 0)));

    assertTrue(body.has("candidateCount"));
    assertEquals(0, body.get("candidateCount").asInt());
  }

  @Test
  void writesTheChoiceWithTheValuesAndTheNote()
      throws JsonProcessingException {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("f-amount", new BigDecimal("18500.50"));
    values.put("f-confirmed", true);
    values.put("f-due", null);

    assertBody("{'taskId':'r-1.token-1','runId':'r-1',"
        + "'activationId':'token-1','step':'approve','action':'choose',"
        + "'exits':['x-ok'],'values':{'f-amount':18500.50,"
        + "'f-confirmed':true,'f-due':null},'note':'Conferido.'}",
        new TaskDecided(BY_ANA, "r-1", "token-1", "approve", "choose",
            List.of("x-ok"), values, Optional.of("Conferido."),
            Optional.empty()));
  }

  @Test
  void writesTheRowsOfAGroupById() throws JsonProcessingException {
    Map<String, Object> values = Map.of("f-partners",
        List.of(
            Map.of("s-name", "Ana", "s-share", new BigDecimal("60.5")),
            Map.of("s-name", "Bruno", "s-signs", false)));

    assertBody("{'taskId':'r-1.token-1','runId':'r-1',"
        + "'activationId':'token-1','step':'approve','action':'complete',"
        + "'values':{'f-partners':[{'s-name':'Ana','s-share':60.5},"
        + "{'s-name':'Bruno','s-signs':false}]}}",
        new TaskDecided(BY_ANA, "r-1", "token-1", "approve", "complete",
            List.of(), values, Optional.empty(), Optional.empty()));
  }

  @Test
  void publishesTheUncheckedFieldsOfTheDecision() {
    TaskDecided decided = new TaskDecided(BY_ANA, "r-1", "token-1", "approve",
        "complete", List.of(), Map.of(), Optional.empty(), Optional.empty(),
        Optional.empty(), List.of("f-cnpj"));

    assertTrue(EventBodies.of(decided)
        .contains("\"uncheckedFields\":[\"f-cnpj\"]"));
  }

  @Test
  void writesTheDecimalWithoutTheExponent() {
    Map<String, Object> values = Map.of("f-amount",
        new BigDecimal("1E+3"));

    String body = EventBodies.of(new TaskDecided(BY_ANA, "r-1", "token-1",
        "approve", "complete", List.of(), values, Optional.empty(),
        Optional.empty()));

    assertTrue(body.contains("\"f-amount\":1000"));
  }

  @Test
  void leavesOutTheEmptyPartsOfARaisedException()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','runId':'r-1',"
        + "'activationId':'token-1','step':'approve','action':'raise',"
        + "'exception':'e-late'}",
        new TaskDecided(BY_ANA, "r-1", "token-1", "approve", "raise",
            List.of(), Map.of(), Optional.empty(), Optional.of("e-late")));
  }

  @Test
  void writesTheRunVersionThatBlockedTheTask()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','runVersion':7}",
        new TaskBlocked(BY_ANA, 7));
  }

  @Test
  void writesTheRunVersionThatReleasedTheTask()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','runVersion':8}",
        new TaskReleased(BY_ANA, 8));
  }

  @Test
  void writesTheStateTheTaskWentBackTo() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','state':'blocked',"
        + "'reason':'run_paused'}",
        new TaskReopened(BY_ANA, "blocked", "run_paused", Optional.empty()));
  }

  @Test
  void writesTheTextOfTheRefusalTheTaskShows()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','state':'open',"
        + "'reason':'invalid_decision','message':'Preencha o campo Valor.'}",
        new TaskReopened(BY_ANA, "open", "invalid_decision",
            Optional.of("Preencha o campo Valor.")));
  }

  @Test
  void writesWhetherTheRaisedExceptionEndsTheStep()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','runId':'r-1',"
        + "'activationId':'token-1','step':'approve','action':'raise',"
        + "'exception':'e-ask','interrupting':false}",
        new TaskDecided(BY_ANA, "r-1", "token-1", "approve", "raise",
            List.of(), Map.of(), Optional.empty(), Optional.of("e-ask"),
            Optional.of(false)));
  }

  @Test
  void writesWhyTheTaskWasSuperseded() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','reason':'run_closed'}",
        new TaskSuperseded(BY_ANA, "run_closed"));
  }

  @Test
  void writesOnlyTheTaskWhenItCloses() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1'}", new TaskClosed(BY_ANA));
  }

  @Test
  void writesOnlyTheTaskWhenItIsClaimedGivenBackOrExpired()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1'}", new TaskClaimed(BY_ANA));
    assertBody("{'taskId':'r-1.token-1'}", new TaskUnclaimed(BY_ANA));
    assertBody("{'taskId':'r-1.token-1'}", new TaskExpired(BY_ANA));
  }

  @Test
  void writesTheKeysOfTheNewCandidates() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','candidates':['ROLE#role-buyers']}",
        new TaskAssigned(BY_ANA, List.of("ROLE#role-buyers"), List.of()));
    assertBody("{'taskId':'r-1.token-1','candidates':['GROUP#g-legal',"
        + "'PERSON#p-bruno','POSITION#pos-1','UNIT#u-1']}",
        new TaskAssigned(BY_ANA, List.of("GROUP#g-legal", "PERSON#p-bruno",
            "POSITION#pos-1", "UNIT#u-1"), List.of()));
  }

  @Test
  void writesWhoAnsweredForTheTaskBefore() throws JsonProcessingException {
    TaskAssigned reassigned = new TaskAssigned(BY_ANA,
        List.of("PERSON#p-bruno"), List.of("PERSON#p-ana"));

    assertBody("{'taskId':'r-1.token-1','candidates':['PERSON#p-bruno'],"
        + "'formerCandidates':['PERSON#p-ana']}", reassigned);
    assertEquals(List.of("PERSON#p-ana"),
        EventBodies.formerCandidatesIn(EventBodies.of(reassigned)));
  }

  @Test
  void writesTheNewPriority() throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','priority':0}",
        new TaskPrioritized(BY_ANA, 0));
  }

  @Test
  void writesWhatTheTaskInheritsFromTheOldOne()
      throws JsonProcessingException {
    assertBody("{'taskId':'r-1.token-1','predecessorId':'r-0.token-1',"
        + "'candidates':['GROUP#g-legal','ROLE#role-buyers'],'priority':1}",
        new TaskInherited(BY_ANA, "r-0.token-1",
            List.of("GROUP#g-legal", "ROLE#role-buyers"), 1));
  }
}
