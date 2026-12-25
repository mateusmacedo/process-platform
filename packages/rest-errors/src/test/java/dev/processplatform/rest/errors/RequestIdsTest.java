package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.vertx.core.Handler;
import io.vertx.core.MultiMap;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.ext.web.RoutingContext;

class RequestIdsTest {

  private final RoutingContext exchange = mock(RoutingContext.class);
  private final MultiMap headers = MultiMap.caseInsensitiveMultiMap();

  @AfterEach
  void forgetTheRequest() {
    MDC.remove("requestId");
  }

  @Test
  void givesTheReceivedIdToTheHeaderAndToTheLog() {
    headers.set("X-Request-Id", "req-1");

    assign();

    assertEquals("req-1", headers.get("X-Request-Id"));
    assertEquals("req-1", MDC.get("requestId"));
    verify(exchange).next();
  }

  @Test
  void givesTheSameGeneratedIdToTheHeaderAndToTheLog() {
    assign();

    String generated = headers.get("X-Request-Id");
    assertEquals(generated, UUID.fromString(generated).toString());
    assertEquals(generated, MDC.get("requestId"));
  }

  @Test
  void dropsTheRefusalOfThePreviousRequest() {
    MDC.put("code", "conflict");

    assign();

    assertNull(MDC.get("code"));
  }

  @Test
  void startsWithoutAMatchedRoute() {
    assign();

    verify(exchange).put("route", "unmatched");
  }

  @ParameterizedTest
  @ValueSource(strings = {"req-1", "01J8Z3KQ7V", "a.b_c-D",
      "0123456789012345678901234567890123456789012345678901234567890123"})
  void acceptsAnIdOfUpTo64SafeCharacters(String received) {
    assertEquals(received, RequestIds.accepted(received));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  ", "com espaço", "quebra\nde linha",
      "aspas\"", "a/b", "ção",
      "01234567890123456789012345678901234567890123456789012345678901234"})
  void replacesAnIdOutsideTheFormat(String received) {
    assertNotEquals(received, RequestIds.accepted(received));
  }

  @SuppressWarnings("unchecked")
  private void assign() {
    HttpServerRequest request = mock(HttpServerRequest.class);
    when(exchange.request()).thenReturn(request);
    when(request.headers()).thenReturn(headers);
    when(request.getHeader(anyString()))
        .thenAnswer(call -> headers.get(call.<String>getArgument(0)));
    Filters filters = mock(Filters.class);
    ArgumentCaptor<Handler<RoutingContext>> handler = ArgumentCaptor
        .forClass(Handler.class);

    new RequestIds().register(filters);

    verify(filters).register(handler.capture(), anyInt());
    handler.getValue().handle(exchange);
  }
}
