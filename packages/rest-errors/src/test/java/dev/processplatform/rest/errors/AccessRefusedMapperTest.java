package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.enterprise.inject.Instance;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class AccessRefusedMapperTest {

  private final HttpHeaders headers = mock(HttpHeaders.class);
  private final List<String> counted = new ArrayList<>();
  private final List<String> lines = new CopyOnWriteArrayList<>();
  private final Logger logger = Logger
      .getLogger(AccessRefusedMapper.class.getName());
  private final ExtHandler handler = new ExtHandler() {
    @Override
    protected void doPublish(ExtLogRecord line) {
      lines.add(line.getFormattedMessage());
    }
  };

  @BeforeEach
  void listen() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    logger.addHandler(handler);
  }

  @AfterEach
  void stopListening() {
    logger.removeHandler(handler);
  }

  private static Instance<AccessFailureCounter> beans(
      List<AccessFailureCounter> counters) {
    @SuppressWarnings("unchecked")
    Instance<AccessFailureCounter> beans = mock(Instance.class);
    doCallRealMethod().when(beans).forEach(any());
    when(beans.iterator()).thenAnswer(call -> counters.iterator());
    return beans;
  }

  private AccessRefusedMapper counting() {
    return new AccessRefusedMapper(beans(List.of(counted::add)));
  }

  private static AccessRefused refusedBy(int status) {
    return (AccessRefused) AccessFailures.translated(
        new WebApplicationException(Response.status(status).build()));
  }

  @Test
  void theUnavailabilityLeavesOneLineAndOneCountWithTheReason() {
    Response response = counting().refused(refusedBy(502), headers);

    assertEquals(503, response.getStatus());
    assertEquals(ErrorResponse.of("access_unavailable",
        "Não foi possível conferir suas permissões agora. "
            + "Tente de novo em instantes.",
        "req-1"), response.getEntity());
    assertEquals(List.of("status_502"), counted);
    assertEquals(1, lines.size());
    assertTrue(lines.getFirst().startsWith("Access unavailable service="));
    assertTrue(
        lines.getFirst().endsWith("reason=status_502 requestId=req-1"));
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 404})
  void theRefusalOfTheSessionOrThePersonIsNotAnUnavailability(int status) {
    AccessRefused refused = refusedBy(status);

    Response response = counting().refused(refused, headers);

    assertEquals(refused.status(), response.getStatus());
    assertEquals(
        ErrorResponse.of(refused.code(), refused.getMessage(), "req-1"),
        response.getEntity());
    assertEquals(List.of(), counted);
    assertEquals(List.of(), lines);
  }

  @Test
  void answersTheSameWithoutACounter() {
    Response response = new AccessRefusedMapper(beans(List.of()))
        .refused(refusedBy(503), headers);

    assertEquals(503, response.getStatus());
    assertEquals(1, lines.size());
  }
}
