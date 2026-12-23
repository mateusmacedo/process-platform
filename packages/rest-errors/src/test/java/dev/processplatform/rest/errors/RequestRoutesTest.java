package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.jboss.resteasy.reactive.server.core.CurrentRequestManager;
import org.jboss.resteasy.reactive.server.core.ResteasyReactiveRequestContext;
import org.jboss.resteasy.reactive.server.mapping.RuntimeResource;
import org.jboss.resteasy.reactive.server.mapping.URITemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.vertx.ext.web.RoutingContext;

class RequestRoutesTest {

  private final RoutingContext exchange = mock(RoutingContext.class);
  private final ResteasyReactiveRequestContext rest = mock(
      ResteasyReactiveRequestContext.class);

  @BeforeEach
  void receiveARequest() {
    when(rest.unwrap(RoutingContext.class)).thenReturn(exchange);
    CurrentRequestManager.set(rest);
  }

  @AfterEach
  void finishTheRequest() {
    CurrentRequestManager.set(null);
  }

  @Test
  void remembersTheTemplateOfTheMatchedRoute() {
    match(new URITemplate("/workspaces/{workspaceId}", true),
        new URITemplate("/tasks/{id}", false));

    new RequestRoutes().remember();

    verify(exchange).put("route", "/workspaces/{workspaceId}/tasks/{id}");
  }

  @Test
  void remembersTheMethodPathWhenTheClassHasNone() {
    match(null, new URITemplate("/me", false));

    new RequestRoutes().remember();

    verify(exchange).put("route", "/me");
  }

  @Test
  void callsARequestWithoutARouteUnmatched() {
    new RequestRoutes().remember();

    verify(exchange).put("route", "unmatched");
  }

  @ParameterizedTest
  @CsvSource({"/tasks,/,/tasks", "tasks,{id},/tasks/{id}", "/,/,/"})
  void joinsTheTwoPathsWithSingleSlashes(String classPath, String methodPath,
      String route) {
    assertEquals(route, RequestRoutes.joined(classPath, methodPath));
  }

  private void match(URITemplate classPath, URITemplate methodPath) {
    RuntimeResource resource = mock(RuntimeResource.class);
    when(resource.getClassPath()).thenReturn(classPath);
    when(resource.getPath()).thenReturn(methodPath);
    when(rest.getTarget()).thenReturn(resource);
  }
}
