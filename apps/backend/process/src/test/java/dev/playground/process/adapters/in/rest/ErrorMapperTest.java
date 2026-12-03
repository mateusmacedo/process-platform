package dev.playground.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.process.core.ProcessError;
import io.quarkus.hibernate.validator.runtime.jaxrs.ResteasyReactiveViolationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Set;
import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  @AfterEach
  void forgetTheInvocation() {
    MDC.remove("AWSRequestId");
  }

  @ParameterizedTest
  @CsvSource({"INVALID_INPUT, 400", "FORBIDDEN, 403", "NOT_FOUND, 404",
      "CONFLICT, 409"})
  void answersADomainErrorWithItsStatusAndCode(ProcessError.Code code,
      int status) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(errorWith(code), headers);

    ErrorResponse.Detail error = detailOf(response);
    assertEquals(status, response.getStatus());
    assertEquals(code.value(), error.code());
    assertEquals("Mensagem segura", error.message());
    assertEquals("req-1", error.requestId());
    assertNull(error.fields());
  }

  @Test
  void usesTheLambdaInvocationIdAsTheRequestId() {
    MDC.put("AWSRequestId", "lambda-1");
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    assertEquals("lambda-1", requestIdOf(ProcessError.notFound("x")));
  }

  @Test
  void generatesARequestIdWhenTheHeaderIsBlank() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("  ");

    assertFalse(requestIdOf(ProcessError.notFound("x")).isBlank());
  }

  @Test
  void generatesARequestIdWhenTheHeaderIsMissing() {
    assertFalse(requestIdOf(ProcessError.notFound("x")).isBlank());
  }

  @Test
  void namesTheLastFieldOfEachRefusedValue() {
    ConstraintViolation<?> name = violation("Não pode ficar em branco",
        node(ElementKind.METHOD, "create"),
        node(ElementKind.PARAMETER, "body"),
        node(ElementKind.PROPERTY, "name"));
    ConstraintViolation<?> id = violation("Formato inválido",
        node(ElementKind.METHOD, "get"), node(ElementKind.PARAMETER, "id"));

    Response response = mapper.invalid(
        new ResteasyReactiveViolationException(Set.of(name, id)), headers);

    ErrorResponse.Detail error = detailOf(response);
    assertEquals(400, response.getStatus());
    assertEquals("invalid_input", error.code());
    assertEquals(List.of(new ErrorResponse.Field("id", "Formato inválido"),
        new ErrorResponse.Field("name", "Não pode ficar em branco")),
        error.fields());
  }

  @Test
  void hidesAnUnexpectedFailureBehindTheInternalCode() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-9");

    Response response = mapper.unexpected(
        new IllegalStateException("tabela fora do ar"), headers);

    ErrorResponse.Detail error = detailOf(response);
    assertEquals(500, response.getStatus());
    assertEquals("internal", error.code());
    assertEquals("Erro interno", error.message());
    assertEquals("req-9", error.requestId());
  }

  @Test
  void keepsTheResponseOfAnHttpFailure() {
    Response gone = Response.status(410).build();

    assertSame(gone,
        mapper.unexpected(new WebApplicationException(gone), headers));
  }

  private String requestIdOf(ProcessError error) {
    return detailOf(mapper.domain(error, headers)).requestId();
  }

  private static ErrorResponse.Detail detailOf(Response response) {
    return ((ErrorResponse) response.getEntity()).error();
  }

  private static ProcessError errorWith(ProcessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> ProcessError.invalidInput("Mensagem segura");
      case FORBIDDEN -> ProcessError.forbidden("Mensagem segura");
      case NOT_FOUND -> ProcessError.notFound("Mensagem segura");
      case CONFLICT -> ProcessError.conflict("Mensagem segura");
    };
  }

  @SuppressWarnings("unchecked")
  private static ConstraintViolation<?> violation(String message,
      Path.Node... nodes) {
    Path path = mock(Path.class);
    when(path.iterator()).thenAnswer(call -> List.of(nodes).iterator());
    ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
    when(violation.getPropertyPath()).thenReturn(path);
    when(violation.getMessage()).thenReturn(message);
    return violation;
  }

  private static Path.Node node(ElementKind kind, String name) {
    Path.Node node = mock(Path.Node.class);
    when(node.getKind()).thenReturn(kind);
    when(node.getName()).thenReturn(name);
    return node;
  }
}
