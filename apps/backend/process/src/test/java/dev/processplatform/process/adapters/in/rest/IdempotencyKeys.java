package dev.processplatform.process.adapters.in.rest;

import java.util.Set;
import java.util.UUID;

import io.quarkus.test.junit.callback.QuarkusTestBeforeEachCallback;
import io.quarkus.test.junit.callback.QuarkusTestMethodContext;
import io.restassured.RestAssured;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

/**
 * Dá a cada gravação dos testes uma chave nova, como o painel faz.
 *
 * <p>
 * NOTE: registrado em {@code META-INF/services}; o teste que precisa do pedido
 * sem chave usa {@code noFiltersOfType(IdempotencyKeys.Header.class)}, e o que
 * põe o cabeçalho fica com o dele.
 */
public final class IdempotencyKeys implements QuarkusTestBeforeEachCallback {

  static final String HEADER = "Idempotency-Key";

  private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH",
      "DELETE");

  @Override
  public void beforeEach(QuarkusTestMethodContext context) {
    RestAssured.replaceFiltersWith(new Header());
  }

  public static final class Header implements Filter {

    @Override
    public Response filter(FilterableRequestSpecification request,
        FilterableResponseSpecification response, FilterContext context) {
      if (WRITES.contains(request.getMethod())
          && !request.getHeaders().hasHeaderWithName(HEADER)) {
        request.header(HEADER, UUID.randomUUID().toString());
      }
      return context.next(request, response);
    }
  }
}
