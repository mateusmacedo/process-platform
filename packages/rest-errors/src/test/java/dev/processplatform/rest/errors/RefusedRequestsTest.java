package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.core.CurrentRequestManager;
import org.jboss.resteasy.reactive.server.core.ResteasyReactiveRequestContext;
import org.jboss.resteasy.reactive.server.mapping.RuntimeResource;
import org.jboss.resteasy.reactive.server.mapping.URITemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.enterprise.inject.Instance;
import jakarta.ws.rs.container.ContainerResponseContext;

class RefusedRequestsTest {

  /** Um corpo de erro próprio de um serviço, com mais do que o comum. */
  private record OwnBody(String code, List<String> actions)
      implements
        CodedReply {
  }

  private final List<RequestRefusal> counted = new ArrayList<>();
  private final ContainerResponseContext response = mock(
      ContainerResponseContext.class);

  @BeforeEach
  void answerARequest() {
    RuntimeResource resource = mock(RuntimeResource.class);
    when(resource.getClassPath())
        .thenReturn(new URITemplate("/workspaces/{workspaceId}/tasks", true));
    ResteasyReactiveRequestContext exchange = mock(
        ResteasyReactiveRequestContext.class);
    when(exchange.getTarget()).thenReturn(resource);
    CurrentRequestManager.set(exchange);
    when(response.getStatus()).thenReturn(409);
  }

  @AfterEach
  void finishTheRequest() {
    CurrentRequestManager.set(null);
    MDC.remove("code");
  }

  @SuppressWarnings("unchecked")
  private static Instance<RefusalCounter> countersOf(
      List<RefusalCounter> beans) {
    Instance<RefusalCounter> counters = mock(Instance.class);
    doAnswer(call -> {
      beans.forEach(call.<Consumer<RefusalCounter>>getArgument(0));
      return null;
    }).when(counters).forEach(any());
    return counters;
  }

  private void answerWith(Object entity, RefusalCounter... counters) {
    when(response.getEntity()).thenReturn(entity);
    new RefusedRequests(countersOf(List.of(counters))).register(response);
  }

  @Test
  void givesTheCodeOfTheRefusalToTheRequestLineAndToTheCounter() {
    answerWith(ErrorResponse.of("task_closed", "A tarefa fechou", "req-1"),
        counted::add);

    assertEquals("task_closed", MDC.get("code"));
    assertEquals(List.of(new RequestRefusal("task_closed", 409,
        "/workspaces/{workspaceId}/tasks")), counted);
    assertEquals(Map.of("code", "task_closed", "status", "409", "route",
        "/workspaces/{workspaceId}/tasks"), counted.getFirst().properties());
  }

  @Test
  void readsTheCodeOfABodyOfTheServiceThatHasOne() {
    answerWith(new OwnBody("card_guarded_column", List.of("complete")),
        counted::add);

    assertEquals("card_guarded_column", MDC.get("code"));
    assertEquals("card_guarded_column", counted.getFirst().code());
  }

  @Test
  void keepsTheCodeInTheLineWhenTheServiceCountsNothing() {
    answerWith(ErrorResponse.of("conflict", "Já existe", "req-1"));

    assertEquals("conflict", MDC.get("code"));
  }

  @Test
  void registersNothingWhenTheReplyIsNotARefusal() {
    answerWith(Map.of("id", "t-1"), counted::add);
    answerWith(null, counted::add);

    assertNull(MDC.get("code"));
    assertTrue(counted.isEmpty());
  }

  @Test
  void theCodeAppearsOnlyInsideTheErrorOfTheBody() {
    JsonNode body = new ObjectMapper()
        .valueToTree(ErrorResponse.of("conflict", "Já existe", "req-1"));

    assertEquals(1, body.size());
    assertEquals("conflict", body.path("error").path("code").asText());
  }
}
