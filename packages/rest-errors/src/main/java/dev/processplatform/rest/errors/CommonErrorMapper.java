package dev.processplatform.rest.errors;

import java.util.Comparator;
import java.util.List;

import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import io.quarkus.hibernate.validator.runtime.jaxrs.ResteasyReactiveViolationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * NOTE: traduz para o corpo de erro comum as falhas que não são de domínio. O
 * erro de domínio de cada serviço tem o mapper do próprio serviço, que vence
 * este por ser de um tipo mais próximo (ADR 0034). Só a falha inesperada vai
 * para o log, uma vez, com o mesmo {@code requestId} da resposta.
 */
public class CommonErrorMapper {

  private static final Logger LOG = Logger.getLogger(CommonErrorMapper.class);
  private static final int BAD_REQUEST = 400;
  private static final int INTERNAL = 500;

  @ServerExceptionMapper
  public Response invalid(ResteasyReactiveViolationException violations,
      HttpHeaders headers) {
    List<ErrorResponse.Field> fields = violations.getConstraintViolations()
        .stream().map(CommonErrorMapper::field)
        .sorted(Comparator.comparing(ErrorResponse.Field::name)).toList();
    return ErrorReplies.json(BAD_REQUEST,
        ErrorResponse.invalid(ErrorReplies.requestId(headers), fields));
  }

  @ServerExceptionMapper
  public Response unexpected(Throwable failure, HttpHeaders headers) {
    if (failure instanceof WebApplicationException http) {
      return http.getResponse();
    }
    String requestId = ErrorReplies.requestId(headers);
    LOG.errorf(failure, "request_failed requestId=%s", requestId);
    return ErrorReplies.json(INTERNAL,
        ErrorResponse.of("internal", "Erro interno", requestId));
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
}
