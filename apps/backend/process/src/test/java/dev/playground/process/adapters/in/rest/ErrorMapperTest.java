package dev.playground.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.process.core.ProcessError;
import dev.playground.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  static Stream<Arguments> domainErrors() {
    return Stream.of(
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, ProcessError>) ProcessError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, ProcessError>) ProcessError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, ProcessError>) ProcessError::conflict,
            409, "conflict"));
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, ProcessError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }
}
