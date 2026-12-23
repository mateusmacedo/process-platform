package dev.processplatform.process.adapters.out.rest;

import java.util.List;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * A consulta do process ao {@code access}: o {@code GET /me}, com a pessoa que
 * chama e as permissões dela por workspace. Só os campos que o process usa; o
 * resto da resposta é ignorado.
 */
@RegisterRestClient(configKey = "access")
@RegisterClientHeaders
public interface AccessClient {

  @GET
  @Path("/me")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Me> me(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization);

  record Me(String id, List<JoinedWorkspace> workspaces) {
  }

  record JoinedWorkspace(String id, List<String> permissions) {
  }
}
