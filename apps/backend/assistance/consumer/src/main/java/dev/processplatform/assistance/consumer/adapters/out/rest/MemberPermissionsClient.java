package dev.processplatform.assistance.consumer.adapters.out.rest;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;

/**
 * As permissões de uma pessoa num espaço, no {@code access}, com a credencial de
 * máquina e o escopo {@code permissions.read}.
 */
@RegisterRestClient(configKey = "access")
@OidcClientFilter
public interface MemberPermissionsClient {

  @GET
  @Path("/workspaces/{workspaceId}/members/{personId}/permissions")
  Uni<Permissions> of(@PathParam("workspaceId") String workspaceId,
      @PathParam("personId") String personId,
      @HeaderParam("X-Request-Id") String requestId);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Permissions(List<String> permissions) {
  }
}
