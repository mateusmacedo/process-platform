package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.SearchPeople;
import dev.playground.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestQuery;

/** NOTE: quem pode buscar é decidido pelo núcleo, no caso de uso. */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/people")
@Authenticated
public class PeopleResource {

  private final Caller caller;
  private final SearchPeople searchPeople;

  PeopleResource(Caller caller, SearchPeople searchPeople) {
    this.caller = caller;
    this.searchPeople = searchPeople;
  }

  @APIResponse(responseCode = "200", description = "Página de pessoas",
      content = @Content(
          schema = @Schema(implementation = PeopleResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<PeopleResponse> search(@RestQuery String query,
      @RestQuery String cursor) {
    return caller.actor()
        .flatMap(actor -> searchPeople
            .execute(new SearchPeople.Command(actor, query, cursor)))
        .map(PeopleResponse::of);
  }
}
