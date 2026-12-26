package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;

/** Quem responde pela tarefa, como a mensagem o traz. */
class DispatchCandidatesTest {

  private static TaskCandidates read(ObjectNode body) {
    return Dispatches
        .of(InboxMessage.of(event("task.dispatched.v1", "evt-1", 3, body)))
        .candidates();
  }

  private static ObjectNode bodyWith(String candidates)
      throws JsonProcessingException {
    ObjectNode body = dispatched("token-1");
    body.set("candidates", JSON.readTree(candidates.replace('\'', '"')));
    return body;
  }

  @Test
  void theMessageWithoutCandidatesIsOfAnyMemberAndTheEmptyListIsOfNobody()
      throws JsonProcessingException {
    assertEquals(TaskCandidates.anyone(), read(dispatched("token-1")));
    assertEquals(TaskCandidates.nobody(), read(bodyWith("[]")));
  }

  @Test
  void readsACandidateOfEachKind() throws JsonProcessingException {
    TaskCandidates candidates = read(
        bodyWith("[{'kind':'person','id':'p-bruno'},"
            + "{'kind':'role','id':'role-buyers'},"
            + "{'kind':'group','id':'g-legal'},"
            + "{'kind':'position','id':'pos-manager'},"
            + "{'kind':'unit','id':'u-south'}]"));

    assertEquals(
        List.of("GROUP#g-legal", "PERSON#p-bruno", "POSITION#pos-manager",
            "ROLE#role-buyers", "UNIT#u-south"),
        candidates.keys());
  }

  @Test
  void theMessageBeforeTheCandidatesKeepsItsAssignee() {
    ObjectNode body = dispatched("token-1");
    body.putObject("assignee").put("kind", "person").put("id", "p-bruno");

    assertEquals(
        TaskCandidates.of(TaskAssignee.person(new PersonId("p-bruno"))),
        read(body));
  }

  @Test
  void theEmptyListPrevailsOverAnAssignee() throws JsonProcessingException {
    ObjectNode body = bodyWith("[]");
    body.putObject("assignee").put("kind", "person").put("id", "p-bruno");

    assertEquals(TaskCandidates.nobody(), read(body));
  }

  @ParameterizedTest
  @ValueSource(strings = {"null", "{}", "'p-bruno'", "[null]",
      "[{'kind':'card-assignee'}]", "[{'kind':'team','id':'t-1'}]",
      "[{'kind':'person'}]", "[{'kind':'role','id':' '}]"})
  void refusesWhatItDoesNotUnderstandInsteadOfOpeningToAnyMember(
      String candidates) throws JsonProcessingException {
    ObjectNode body = bodyWith(candidates);

    assertThrows(IllegalArgumentException.class, () -> read(body));
  }

  @Test
  void refusesMoreCandidatesThanTheTaskTakes() {
    ObjectNode body = dispatched("token-1");
    ArrayNode listed = body.putArray("candidates");
    for (int index = 0; index <= TaskCandidates.MAX; index++) {
      listed.addObject().put("kind", "group").put("id", "g-" + index);
    }

    assertThrows(TaskError.class, () -> read(body));
  }
}
