package dev.processplatform.integration.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.LogContext;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;

class RequestCaptureLogContextTest {

  private final MultivaluedHashMap<String, String> parameters = new MultivaluedHashMap<>();

  @AfterEach
  void clearTheMdc() {
    LogContext.clear();
  }

  private void capture() {
    ContainerRequestContext request = mock(ContainerRequestContext.class);
    UriInfo uri = mock(UriInfo.class);
    HttpHeaders headers = mock(HttpHeaders.class);
    when(request.getUriInfo()).thenReturn(uri);
    when(uri.getPathParameters()).thenReturn(parameters);
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    new RequestCapture().capture(request, headers);
  }

  @Test
  void putsTheKeysOfTheRouteInTheMdcUntilTheResponse() {
    parameters.putSingle("workspaceId", "w-1");
    parameters.putSingle("webhookId", "wh-1");
    capture();
    Object workspace = MDC.get(LogContext.WORKSPACE_ID);
    Object operation = MDC.get(LogContext.OPERATION_ID);

    new RequestCapture().release();

    assertEquals("w-1", workspace);
    assertEquals("req-1", operation);
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }

  @Test
  void leavesTheWorkspaceOutWhenTheRouteHasNone() {
    capture();

    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    assertEquals("req-1", MDC.get(LogContext.OPERATION_ID));
  }
}
