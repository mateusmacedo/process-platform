package dev.processplatform.access.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.ListJoinedWorkspaces;
import dev.processplatform.access.core.application.service.ListRecentWorkspaces;
import dev.processplatform.access.core.application.service.SaveRecentWorkspace;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@APIResponse(responseCode = "404",
    description = "Primeiro acesso de uma identidade que o provedor não conhece",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "503",
    description = "O provedor de identidade não respondeu no primeiro acesso",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/me")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class MeResource {

  private static final Logger LOG = Logger.getLogger(MeResource.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();
  private static final String WORKSPACE_SWITCHES = "WorkspaceSwitches";

  private final Caller caller;
  private final ListJoinedWorkspaces listJoinedWorkspaces;
  private final ListRecentWorkspaces listRecentWorkspaces;
  private final SaveRecentWorkspace saveRecentWorkspace;
  private final KeyedRequests keyed;
  private final IncomingRequest incoming;

  MeResource(Caller caller, ListJoinedWorkspaces listJoinedWorkspaces,
      ListRecentWorkspaces listRecentWorkspaces,
      SaveRecentWorkspace saveRecentWorkspace, KeyedRequests keyed,
      IncomingRequest incoming) {
    this.caller = caller;
    this.listJoinedWorkspaces = listJoinedWorkspaces;
    this.listRecentWorkspaces = listRecentWorkspaces;
    this.saveRecentWorkspace = saveRecentWorkspace;
    this.keyed = keyed;
    this.incoming = incoming;
  }

  @APIResponse(responseCode = "200",
      description = "A pessoa que chama e os workspaces de que ela participa;"
          + " quem administra a plataforma participa de todos",
      content = @Content(schema = @Schema(implementation = MeResponse.class)))
  @GET
  public Uni<MeResponse> me() {
    boolean platformAdmin = caller.platformAdmin();
    return caller.refreshedPerson()
        .flatMap(person -> listJoinedWorkspaces
            .execute(new Actor(person.id(), platformAdmin))
            .flatMap(workspaces -> listRecentWorkspaces
                .execute(person.id(), workspaces)
                .map(recent -> MeResponse.of(person, platformAdmin,
                    workspaces, recent))));
  }

  @APIResponse(responseCode = "204",
      description = "O workspace passa a ser o último que a pessoa abriu")
  @APIResponse(responseCode = "400",
      description = "Falta a chave de repetição",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Workspace que não existe ou que a pessoa não alcança",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Chave de repetição usada em outro pedido, pedido ainda em"
          + " andamento ou lista alterada ao mesmo tempo",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Operation(extensions = @Extension(name = "x-revision-exempt",
      value = "Põe um elemento num conjunto e não sobrescreve mudança"))
  @PUT
  @Path("/recent-workspaces/{id}")
  public Uni<Void> openWorkspace(@RestPath @NotBlank String id,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    Map<String, String> route = incoming.route();
    return keyed
        .run("save_recent_workspace", key,
            command -> caller.actor()
                .flatMap(actor -> saveRecentWorkspace.execute(
                    new SaveRecentWorkspace.Command(actor, new WorkspaceId(id)),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            recordSwitch(route, id);
          }
        }).replaceWithVoid();
  }

  // WHY: a linha sai na continuação do cliente do DynamoDB, onde as chaves do
  // pedido podem não chegar; por isso elas são lidas na entrada da rota.
  private static void recordSwitch(Map<String, String> route,
      String workspaceId) {
    LogContext.during(route,
        () -> LOG.infof("Recent workspace saved workspaceId=%s", workspaceId));
    METRICS.count(WORKSPACE_SWITCHES, 1, Map.of());
  }
}
