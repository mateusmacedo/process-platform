package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskResolution;
import dev.processplatform.board.core.domain.model.TaskState;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.process.cel.CelExpressionEngine;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

class TaskServiceTasksTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final TaskId TASK = new TaskId("run-1.token-3");
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private final TaskClient client = mock(TaskClient.class);
  private final JsonWebToken token = mock(JsonWebToken.class);
  private final TaskServiceTasks tasks = new TaskServiceTasks(client, token,
      new CelExpressionEngine());

  @BeforeEach
  void signIn() {
    when(token.getRawToken()).thenReturn("token-ana");
  }

  private void answer(Uni<TaskClient.Task> response) {
    when(client.task(anyString(), anyString(), anyString()))
        .thenReturn(response);
  }

  private static TaskClient.Task task(String run, String card, String state) {
    return new TaskClient.Task(run, card, "Etapa", state, "complete",
        List.of());
  }

  private static TaskClient.Field field(boolean required) {
    return new TaskClient.Field("f1", "text", required, null, null);
  }

  private static TaskClient.Field checkbox() {
    return new TaskClient.Field("f1", "checkbox", false, "empresa", null);
  }

  private static TaskClient.Field taxNumberWhen(String rule) {
    return new TaskClient.Field("f2", "text", true, "cnpj", rule);
  }

  private ProcessTask find() {
    return tasks.find(LEGAL, TASK).await().atMost(PATIENCE);
  }

  private BoardError refusal() {
    return assertThrows(BoardError.class, this::find);
  }

  @Test
  void describesTheTaskWithTheCredentialOfThePerson() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Revisar cláusulas", "open", "complete",
        List.of(field(false)))));

    ProcessTask found = find();

    assertEquals(new ProcessTask(TASK, new RunId("run-1"),
        new CardId("card-7"), "Revisar cláusulas", TaskState.OPEN), found);
    verify(client).task("Bearer token-ana", "w-legal", "run-1.token-3");
  }

  @Test
  void tellsThatTheStepAsksForAChoice() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Aprovar", "open", "choose", null)));

    ProcessTask found = find();

    assertEquals(TaskResolution.CHOOSE, found.resolution());
    assertTrue(found.needsInput());
  }

  @Test
  void tellsThatTheStepHasARequiredField() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Revisar", "open", "complete",
        Arrays.asList(null, field(false), field(true)))));

    assertTrue(find().requiredFields());
  }

  @Test
  void doesNotChargeARequiredFieldThatItsRuleHides() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Revisar", "open", "complete",
        List.of(checkbox(), taxNumberWhen("formulario.empresa")))));

    assertFalse(find().needsInput());
  }

  @Test
  void chargesARequiredFieldThatItsRuleShowsWithoutAnyAnswer() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Revisar", "open", "complete",
        List.of(checkbox(), taxNumberWhen("!formulario.empresa")))));

    assertTrue(find().needsInput());
  }

  @Test
  void chargesARequiredGroupWhoseSubfieldsItDoesNotRead() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Informar os sócios", "open", "complete",
        List.of(new TaskClient.Field("f1", "group", true, "socios", null),
            taxNumberWhen("size(formulario.socios) > 1")))));

    assertTrue(find().needsInput());
  }

  @Test
  void answersNothingWhenTheTaskDoesNotExist() {
    answer(Uni.createFrom().failure(new WebApplicationException(404)));

    assertNull(find());
  }

  @Test
  void refusesThePersonWhoCannotReadTasks() {
    answer(Uni.createFrom().failure(new WebApplicationException(403)));

    assertEquals(BoardError.Code.FORBIDDEN, refusal().code());
  }

  @Test
  void answersAControlledErrorWhenTheTaskServiceFails() {
    answer(Uni.createFrom().failure(new WebApplicationException(500)));

    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());
  }

  @Test
  void answersAControlledErrorWhenTheTaskServiceDoesNotAnswer() {
    answer(Uni.createFrom().failure(new ProcessingException("timeout")));

    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());
  }

  @Test
  void answersAControlledErrorForATaskWithoutItsRunCardOrState() {
    answer(Uni.createFrom().item(task(null, "card-7", "open")));
    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());

    answer(Uni.createFrom().item(task("run-1", " ", "open")));
    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());

    answer(Uni.createFrom().item(task("run-1", "card-7", "lost")));
    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());
  }

  @Test
  void answersAControlledErrorForATaskWithoutTheResolutionOfItsStep() {
    answer(Uni.createFrom().item(new TaskClient.Task("run-1", "card-7",
        "Etapa", "open", "guess", List.of())));

    assertEquals(BoardError.Code.TASK_UNAVAILABLE, refusal().code());
  }
}
