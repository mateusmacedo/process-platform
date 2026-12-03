package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.ProcessError;
import io.quarkus.hibernate.validator.runtime.jaxrs.ResteasyReactiveViolationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * NOTE: traduz as falhas para o corpo de erro comum. O {@code requestId} é o da
 * invocação da Lambda; em container, o do cabeçalho {@code X-Request-Id} ou um
 * gerado aqui. Só a falha inesperada vai para o log, uma vez, com o mesmo id.
 */
public class ErrorMapper {

  private static final Logger LOG = Logger.getLogger(ErrorMapper.class);
  private static final String LAMBDA_REQUEST_ID = "AWSRequestId";
  private static final String REQUEST_ID_HEADER = "X-Request-Id";
  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int INTERNAL = 500;

  @ServerExceptionMapper
  public Response domain(ProcessError error, HttpHeaders headers) {
    return json(statusOf(error.code()), ErrorResponse.of(error.code().value(),
        error.getMessage(), requestId(headers)));
  }

  @ServerExceptionMapper
  public Response invalid(ResteasyReactiveViolationException violations,
      HttpHeaders headers) {
    List<ErrorResponse.Field> fields = violations.getConstraintViolations()
        .stream().map(ErrorMapper::field)
        .sorted(Comparator.comparing(ErrorResponse.Field::name)).toList();
    return json(BAD_REQUEST,
        ErrorResponse.invalid(requestId(headers), fields));
  }

  @ServerExceptionMapper
  public Response unexpected(Throwable failure, HttpHeaders headers) {
    if (failure instanceof WebApplicationException http) {
      return http.getResponse();
    }
    String requestId = requestId(headers);
    LOG.errorf(failure, "request_failed requestId=%s", requestId);
    return json(INTERNAL,
        ErrorResponse.of("internal", "Erro interno", requestId));
  }

  private static int statusOf(ProcessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT -> CONFLICT;
    };
  }

  // WHY: o caminho da violação começa pelo método e pelo parâmetro da rota, que
  // não dizem nada a quem chama; o nome que importa é o do último campo.
  private static ErrorResponse.Field field(ConstraintViolation<?> violation) {
    String name = "";
    for (Path.Node node : violation.getPropertyPath()) {
      if (node.getKind() == ElementKind.PROPERTY
          || node.getKind() == ElementKind.PARAMETER) {
        name = node.getName();
      }
    }
    return new ErrorResponse.Field(name, violation.getMessage());
  }

  private static String requestId(HttpHeaders headers) {
    Object fromLambda = MDC.get(LAMBDA_REQUEST_ID);
    if (fromLambda != null) {
      return fromLambda.toString();
    }
    String fromHeader = headers.getHeaderString(REQUEST_ID_HEADER);
    if (fromHeader != null && !fromHeader.isBlank()) {
      return fromHeader;
    }
    return UUID.randomUUID().toString();
  }

  private static Response json(int status, ErrorResponse body) {
    return Response.status(status).type(MediaType.APPLICATION_JSON)
        .entity(body).build();
  }
}
