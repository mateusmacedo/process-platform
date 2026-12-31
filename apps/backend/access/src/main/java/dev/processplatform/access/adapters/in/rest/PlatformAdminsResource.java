package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.GrantPlatformAdmin;
import dev.processplatform.access.core.application.service.ListPlatformAdmins;
import dev.processplatform.access.core.application.service.RevokePlatformAdmin;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: quem pode listar, conceder e retirar a administração da plataforma é
 * decidido pelo núcleo; a regra do último administrador também.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "503",
    description = "O provedor de identidade não respondeu",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/platform-admins")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class PlatformAdminsResource {

  private final Caller caller;
  private final ListPlatformAdmins listPlatformAdmins;
  private final GrantPlatformAdmin grantPlatformAdmin;
  private final RevokePlatformAdmin revokePlatformAdmin;
  private final KeyedRequests keyed;

  PlatformAdminsResource(Caller caller,
      ListPlatformAdmins listPlatformAdmins,
      GrantPlatformAdmin grantPlatformAdmin,
      RevokePlatformAdmin revokePlatformAdmin,
      KeyedRequests keyed) {
    this.caller = caller;
    this.listPlatformAdmins = listPlatformAdmins;
    this.grantPlatformAdmin = grantPlatformAdmin;
    this.revokePlatformAdmin = revokePlatformAdmin;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "As pessoas que administram a plataforma",
      content = @Content(
          schema = @Schema(implementation = PlatformAdminsResponse.class)))
  @GET
  public Uni<PlatformAdminsResponse> list() {
    return caller.actor().flatMap(listPlatformAdmins::execute)
        .map(PlatformAdminsResponse::of);
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "Conflito",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204",
      description = "A pessoa administra a plataforma")
  @APIResponse(responseCode = "403",
      description = "Sem permissão, ou a pessoa está desativada"
          + " (person_inactive)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Pessoa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Operation(extensions = @Extension(name = "x-revision-exempt",
      value = "Põe um elemento num conjunto e não sobrescreve mudança"))
  @PUT
  @Path("/{personId}")
  public Uni<Void> grant(@RestPath @NotBlank String personId,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("grant_platform_admin", key,
            command -> caller.actor().flatMap(actor -> grantPlatformAdmin
                .execute(actor, new PersonId(personId), command)))
        .replaceWithVoid();
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204",
      description = "A pessoa não administra mais a plataforma")
  @APIResponse(responseCode = "404", description = "Pessoa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "É a última pessoa que administra a plataforma",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Operation(extensions = @Extension(name = "x-revision-exempt",
      value = "Tira um elemento de um conjunto e não sobrescreve mudança"))
  @DELETE
  @Path("/{personId}")
  public Uni<Void> revoke(@RestPath @NotBlank String personId,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("revoke_platform_admin", key,
            command -> caller.actor().flatMap(actor -> revokePlatformAdmin
                .execute(actor, new PersonId(personId), command)))
        .replaceWithVoid();
  }
}
