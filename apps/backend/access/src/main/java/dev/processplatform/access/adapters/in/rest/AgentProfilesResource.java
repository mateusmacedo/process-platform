package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** O catálogo de perfis de agente, igual para todos os workspaces. */
@Path("/agent-profiles")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class AgentProfilesResource {

  private final AgentProfiles profiles;

  AgentProfilesResource(AgentProfiles profiles) {
    this.profiles = profiles;
  }

  @APIResponse(responseCode = "200", description = "Todas as versões",
      content = @Content(
          schema = @Schema(implementation = AgentProfilesResponse.class)))
  @GET
  public AgentProfilesResponse listAgentProfiles() {
    return AgentProfilesResponse.of(profiles.all());
  }
}
