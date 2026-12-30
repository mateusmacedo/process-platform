package dev.processplatform.assistance.adapters.out.rest;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.smallrye.mutiny.Uni;

/** As permissões de quem fez o pedido, no {@code access}. */
@RegisterRestClient(configKey = "access")
@RegisterClientHeaders
public interface AccessClient {

  @GET
  @Path("/me")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Me> me(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Me(String id, List<JoinedWorkspace> workspaces) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record JoinedWorkspace(String id, List<String> permissions) {
  }
}
