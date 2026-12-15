package dev.playground.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.outbox.LogContext;
import io.quarkus.logging.json.runtime.JsonFormatter;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;
import java.util.Map;
import java.util.logging.Level;
import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RequestCaptureLogContextTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MultivaluedHashMap<String, String> parameters = new MultivaluedHashMap<>();

  @AfterEach
  void clearTheMdc() {
    LogContext.clear();
  }

  private void capture(String path) {
    ContainerRequestContext request = mock(ContainerRequestContext.class);
    UriInfo uri = mock(UriInfo.class);
    HttpHeaders headers = mock(HttpHeaders.class);
    when(request.getMethod()).thenReturn("GET");
    when(request.getUriInfo()).thenReturn(uri);
    when(uri.getPath()).thenReturn(path);
    when(uri.getPathParameters()).thenReturn(parameters);
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    new RequestCapture(new IncomingRequest()).capture(request, headers);
  }

  @Test
  void putsTheKeysOfTheRouteInTheMdcUntilTheResponse() {
    parameters.putSingle("workspaceId", "w-1");
    parameters.putSingle("cardId", "c-1");

    capture("/v1/workspaces/w-1/cards/c-1");
    Object workspace = MDC.get(LogContext.WORKSPACE_ID);
    Object operation = MDC.get(LogContext.OPERATION_ID);
    new RequestCapture(new IncomingRequest()).release();

    assertEquals("w-1", workspace);
    assertEquals("req-1", operation);
    assertNull(MDC.get(LogContext.WORKSPACE_ID));
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }

  @Test
  void readsTheWorkspaceTheCardAndTheRunOfThePath() {
    parameters.putSingle("workspaceId", "w-1");
    parameters.putSingle("cardId", "c-1");
    parameters.putSingle("runId", "r-1");
    parameters.putSingle("other", "x");

    Map<String, String> fields = RequestCapture.logFieldsOf(parameters,
        "req-1");

    assertEquals("w-1", fields.get(LogContext.WORKSPACE_ID));
    assertEquals("c-1", fields.get(LogContext.CARD_ID));
    assertEquals("r-1", fields.get(LogContext.RUN_ID));
    assertEquals("req-1", fields.get(LogContext.OPERATION_ID));
    assertFalse(fields.containsKey("other"));
  }

  @Test
  void writesTheKeysAsFieldsOfTheMdcObjectOfTheJsonLog() throws Exception {
    ExtLogRecord record = new ExtLogRecord(Level.INFO, "request_failed",
        RequestCaptureLogContextTest.class.getName());
    record.setMdc(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "req-1"));

    JsonNode line = JSON.readTree(new JsonFormatter().format(record));

    assertEquals("w-1", line.path("mdc").path("workspaceId").asText());
    assertEquals("req-1", line.path("mdc").path("operationId").asText());
  }
}
