package dev.processplatform.access.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  static Stream<Arguments> domainErrors() {
    return Stream.of(
        Arguments.of((Function<String, AccessError>) AccessError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, AccessError>) AccessError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, AccessError>) AccessError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, AccessError>) AccessError::conflict,
            409, "conflict"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::alreadyMember, 409,
            "already_member"),
        Arguments.of((Function<String, AccessError>) AccessError::roleInUse,
            409, "role_in_use"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::groupNameTaken, 409,
            "group_name_taken"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::agentNameTaken, 409,
            "agent_name_taken"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::lastAdminRole, 409,
            "last_admin_role"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::lastPlatformAdmin, 409,
            "last_platform_admin"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::identityUnavailable,
            503, "identity_unavailable"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::identityExists, 409,
            "identity_exists"),
        Arguments.of(
            (Function<String, AccessError>) AccessError::identityNotFound,
            404, "identity_not_found"));
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, AccessError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }
}
