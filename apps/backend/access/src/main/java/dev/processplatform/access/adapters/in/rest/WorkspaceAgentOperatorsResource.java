package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.SwitchAgentOperators;
import dev.processplatform.access.core.application.service.ViewAgentOperators;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;

import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/** A chave dos agentes operadores do workspace, desligada por padrão. */
@Path("/workspaces/{id}/agent-operators")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceAgentOperatorsResource {

  private final Caller caller;
  private final ViewAgentOperators viewAgentOperators;
  private final SwitchAgentOperators switchAgentOperators;
  private final KeyedRequests keyed;

  WorkspaceAgentOperatorsResource(Caller caller,
      ViewAgentOperators viewAgentOperators,
      SwitchAgentOperators switchAgentOperators, KeyedRequests keyed) {
    this.caller = caller;
    this.viewAgentOperators = viewAgentOperators;
    this.switchAgentOperators = switchAgentOperators;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200", description = "A chave",
      headers = @Header(ref = IfMatch.ETAG),
      content = @Content(
          schema = @Schema(implementation = AgentOperatorsResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<AgentOperatorsResponse> viewAgentOperators(
      @RestPath @NotBlank String id) {
    return caller.actor()
        .flatMap(
            actor -> viewAgentOperators.execute(actor, new WorkspaceId(id)))
        .map(AgentOperatorsResponse::of);
  }

  @APIResponse(responseCode = "200", description = "A chave gravada",
      headers = @Header(ref = IfMatch.ETAG),
      content = @Content(
          schema = @Schema(implementation = AgentOperatorsResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Chave repetida em outro pedido (idempotency_key_reused) "
          + "ou gravação disputada (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O registro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<AgentOperatorsResponse> switchAgentOperators(
      @RestPath @NotBlank String id,
      @NotNull @Valid AgentOperatorsRequest request, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("switch_agent_operators", key,
            command -> caller.actor()
                .flatMap(actor -> switchAgentOperators.execute(
                    new SwitchAgentOperators.Command(actor,
                        new WorkspaceId(id), request.enabled(), expected),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.agentOperatorsSwitched(answer.value());
          }
        }).map(answer -> AgentOperatorsResponse.of(answer.value()));
  }
}
