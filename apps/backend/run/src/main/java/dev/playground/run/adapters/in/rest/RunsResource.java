package dev.playground.run.adapters.in.rest;

import io.quarkus.security.Authenticated;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: rota mínima da fundação: fixa a autenticação, o workspace na rota e o
 * formato da lista, e dá lugar à lista de verdade quando as execuções chegarem
 * ao serviço.
 */
@Path("/v1/workspaces/{workspaceId}/runs")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class RunsResource {

  @GET
  public RunsResponse list(@PathParam("workspaceId") String workspaceId) {
    return RunsResponse.empty();
  }
}
