package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.SearchPeople;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.resteasy.reactive.RestQuery;

/** NOTE: quem pode buscar é decidido pelo núcleo, no caso de uso. */
@Path("/people")
@Authenticated
public class PeopleResource {

  private final Caller caller;
  private final SearchPeople searchPeople;

  PeopleResource(Caller caller, SearchPeople searchPeople) {
    this.caller = caller;
    this.searchPeople = searchPeople;
  }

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
