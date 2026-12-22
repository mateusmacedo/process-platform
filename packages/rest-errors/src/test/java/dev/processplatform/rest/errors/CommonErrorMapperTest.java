package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.hibernate.validator.runtime.jaxrs.ResteasyReactiveViolationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class CommonErrorMapperTest {

  private final CommonErrorMapper mapper = new CommonErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  @BeforeEach
  void sendARequestId() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
  }

  @Test
  void listsTheRejectedFieldsSortedByName() {
    Set<ConstraintViolation<?>> violations = Set.of(
        violation("deve ter um nome", node(ElementKind.METHOD, "create"),
            node(ElementKind.PARAMETER, "body"),
            node(ElementKind.PROPERTY, "name")),
        violation("deve ser válido", node(ElementKind.METHOD, "create"),
            node(ElementKind.PARAMETER, "email")));

    Response response = mapper
        .invalid(new ResteasyReactiveViolationException(violations), headers);

    assertEquals(400, response.getStatus());
    assertEquals(
        ErrorResponse.invalid("req-1",
            List.of(new ErrorResponse.Field("email", "deve ser válido"),
                new ErrorResponse.Field("name", "deve ter um nome"))),
        response.getEntity());
  }

  @Test
  void leavesTheFieldNameEmptyWhenThePathHasNoFieldOrParameter() {
    Set<ConstraintViolation<?>> violations = Set.of(violation("inválido",
        node(ElementKind.METHOD, "create"), node(ElementKind.BEAN, null)));

    Response response = mapper
        .invalid(new ResteasyReactiveViolationException(violations), headers);

    ErrorResponse body = (ErrorResponse) response.getEntity();
    assertEquals(List.of(new ErrorResponse.Field("", "inválido")),
        body.error().fields());
  }

  @Test
  void passesAnHttpFailureThroughWithItsOwnResponse() {
    Response notFound = Response.status(404).build();

    Response response = mapper
        .unexpected(new WebApplicationException(notFound), headers);

    assertSame(notFound, response);
  }

  @Test
  void hidesAnUnexpectedFailureBehindTheInternalCode() {
    Response response = mapper
        .unexpected(new IllegalStateException("tabela fora do ar"), headers);

    assertEquals(500, response.getStatus());
    assertEquals(ErrorResponse.of("internal", "Erro interno", "req-1"),
        response.getEntity());
  }

  private static ConstraintViolation<?> violation(String message,
      Path.Node... nodes) {
    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    Path path = mock(Path.class);
    List<Path.Node> pathNodes = new ArrayList<>(List.of(nodes));
    when(path.iterator()).thenAnswer(call -> pathNodes.iterator());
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
