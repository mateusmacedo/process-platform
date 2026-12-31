package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.CreateAgent;
import dev.processplatform.access.core.application.service.ListAgents;
import dev.processplatform.access.core.application.service.UpdateAgent;
import dev.processplatform.access.core.application.service.ViewAgent;
import dev.processplatform.access.core.domain.model.AgentId;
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
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * Os agentes operadores do workspace (ADR 0067).
 *
 * <p>
 * NOTE: quem participa os lista; o cadastro completo e as alterações são de quem
 * administra o workspace, e é o núcleo que decide.
 */
@Path("/workspaces/{id}/agents")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceAgentsResource {

  private static final int CREATED = 201;

  private final Caller caller;
  private final ListAgents listAgents;
  private final ViewAgent viewAgent;
  private final CreateAgent createAgent;
  private final UpdateAgent updateAgent;
  private final KeyedRequests keyed;

  WorkspaceAgentsResource(Caller caller, ListAgents listAgents,
      ViewAgent viewAgent, CreateAgent createAgent, UpdateAgent updateAgent,
      KeyedRequests keyed) {
    this.caller = caller;
    this.listAgents = listAgents;
    this.viewAgent = viewAgent;
    this.createAgent = createAgent;
    this.updateAgent = updateAgent;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "Os agentes, em ordem de nome",
      content = @Content(
          schema = @Schema(implementation = AgentsResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<AgentsResponse> listAgents(@RestPath @NotBlank String id) {
    return caller.actor()
        .flatMap(actor -> listAgents.execute(actor, new WorkspaceId(id)))
        .map(AgentsResponse::of);
  }

  @APIResponse(responseCode = "200", description = "O cadastro completo",
      headers = @Header(ref = IfMatch.ETAG),
      content = @Content(
          schema = @Schema(implementation = AgentResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{agentId}")
  public Uni<AgentResponse> viewAgent(@RestPath @NotBlank String id,
      @RestPath @NotBlank String agentId) {
    return caller.actor()
        .flatMap(actor -> viewAgent.execute(actor, new WorkspaceId(id),
            new AgentId(agentId)))
        .map(AgentResponse::of);
  }

  @APIResponse(responseCode = "201", description = "Agente cadastrado",
      headers = @Header(ref = IfMatch.ETAG),
      content = @Content(
          schema = @Schema(implementation = AgentResponse.class)))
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
      description = "Outro agente do espaço já tem o nome "
          + "(agent_name_taken), chave repetida em outro pedido "
          + "(idempotency_key_reused) ou gravação disputada "
          + "(conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  public Uni<AgentResponse> createAgent(@RestPath @NotBlank String id,
      @NotNull @Valid AgentRequest request, HttpHeaders headers,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    return keyed
        .run("create_agent", key,
            command -> caller.actor()
                .flatMap(actor -> createAgent.execute(new CreateAgent.Command(
                    actor, new WorkspaceId(id), request.registration()),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.agentCreated(answer.value().agent());
          }
        }).map(answer -> AgentResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "200", description = "Agente alterado",
      headers = @Header(ref = IfMatch.ETAG),
      content = @Content(
          schema = @Schema(implementation = AgentResponse.class)))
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
      description = "Outro agente do espaço já tem o nome "
          + "(agent_name_taken), chave repetida em outro pedido "
          + "(idempotency_key_reused) ou gravação disputada "
          + "(conflict)",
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
  @Path("/{agentId}")
  public Uni<AgentResponse> updateAgent(@RestPath @NotBlank String id,
      @RestPath @NotBlank String agentId,
      @NotNull @Valid AgentRequest request, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("update_agent", key,
            command -> caller.actor()
                .flatMap(actor -> updateAgent.execute(new UpdateAgent.Command(
                    actor, new WorkspaceId(id), new AgentId(agentId),
                    request.registration(), expected), command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.agentUpdated(answer.value().agent());
          }
        }).map(answer -> AgentResponse.of(answer.value()));
  }
}
