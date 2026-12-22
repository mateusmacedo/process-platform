package dev.processplatform.board.adapters.in.rest;

import java.util.UUID;

import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

/**
 * Dá a cada pedido de teste uma chave de idempotência nova, quando o teste
 * não manda a dele; o teste da própria chave manda a sua ou tira o filtro.
 */
final class FreshKeys implements Filter {

  static final FreshKeys FILTER = new FreshKeys();
  static final String HEADER = "Idempotency-Key";

  private FreshKeys() {
  }

  @Override
  public Response filter(FilterableRequestSpecification request,
      FilterableResponseSpecification response, FilterContext context) {
    if (!request.getHeaders().hasHeaderWithName(HEADER)) {
      request.header(HEADER, UUID.randomUUID().toString());
    }
    return context.next(request, response);
  }
}
