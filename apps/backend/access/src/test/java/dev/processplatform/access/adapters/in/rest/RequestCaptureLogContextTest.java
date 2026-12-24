package dev.processplatform.access.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.logging.Level;

import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.LogContext;
import io.quarkus.logging.json.runtime.JsonFormatter;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;

class RequestCaptureLogContextTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MultivaluedHashMap<String, String> parameters = new MultivaluedHashMap<>();
  private final RequestCapture filter = new RequestCapture();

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
    filter.capture(request, headers);
  }

  @Test
  void putsTheKeysOfTheDirectoryRouteInTheMdcUntilTheResponse() {
    parameters.putSingle("id", "w-1");
    parameters.putSingle("groupId", "g-1");

    capture();
    Object workspace = MDC.get(LogContext.WORKSPACE_ID);
    Object operation = MDC.get(LogContext.OPERATION_ID);
    filter.release();

    assertEquals("w-1", workspace);
    assertEquals("req-1", operation);
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }

  @Test
  void leavesTheWorkspaceOutOfTheRouteThatHasNone() {
    parameters.putSingle("personId", "p-1");

    capture();

    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    assertEquals("req-1", MDC.get(LogContext.OPERATION_ID));
  }

  @Test
  void writesTheKeysAsFieldsOfTheMdcObjectOfTheJsonLog() throws Exception {
    ExtLogRecord logRecord = new ExtLogRecord(Level.INFO,
        "directory_group_changed",
        RequestCaptureLogContextTest.class.getName());
    logRecord.setMdc(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "req-1"));

    JsonNode line = JSON.readTree(new JsonFormatter().format(logRecord));

    assertEquals("w-1", line.path("mdc").path("workspaceId").asText());
    assertEquals("req-1", line.path("mdc").path("operationId").asText());
  }
}
