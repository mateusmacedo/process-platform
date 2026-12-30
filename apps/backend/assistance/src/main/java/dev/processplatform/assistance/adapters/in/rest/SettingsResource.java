package dev.processplatform.assistance.adapters.in.rest;

import java.nio.charset.StandardCharsets;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.UriInfo;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.ChangeSettings;
import dev.processplatform.assistance.core.application.service.ReadMonthlySpend;
import dev.processplatform.assistance.core.application.service.ReadSettings;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.RequestHash;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

/** A operação assistida do espaço: ligar, desligar e escolher o fornecedor. */
@Path("/v1/workspaces/{workspaceId}/assistance/settings")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class SettingsResource {

  private static final Logger LOG = Logger.getLogger(SettingsResource.class);

  private final ReadSettings readSettings;
  private final ChangeSettings changeSettings;
  private final ReadMonthlySpend readSpend;

  SettingsResource(ReadSettings readSettings, ChangeSettings changeSettings,
      ReadMonthlySpend readSpend) {
    this.readSettings = readSettings;
    this.changeSettings = changeSettings;
    this.readSpend = readSpend;
  }

  @APIResponse(responseCode = "200", description = "A configuração do espaço",
      headers = @Header(ref = RestHeaders.ETAG),
      content = @Content(
          schema = @Schema(implementation = SettingsResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<RestResponse<SettingsResponse>> read(
      @RestPath String workspaceId) {
    return readSettings.execute(new WorkspaceId(workspaceId))
        .flatMap(seen -> seen.showsSpend()
            ? reply(seen.settings())
            : Uni.createFrom().item(reply(seen.settings(), null)));
  }

  @APIResponse(responseCode = "200", description = "A configuração gravada",
      headers = @Header(ref = RestHeaders.ETAG),
      content = @Content(
          schema = @Schema(implementation = SettingsResponse.class)))
  @APIResponse(responseCode = "400", description = "Pedido inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem permissão ou espaço excluído",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Falta o fornecedor, ou chave reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = "A revisão mudou",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Sem If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<RestResponse<SettingsResponse>> change(
      @RestPath String workspaceId,
      @RestHeader(RestHeaders.IF_MATCH) String ifMatch,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      SettingsBody body, @Context UriInfo uri) {
    if (body == null) {
      throw AssistanceError.invalidInput("Informe a configuração.");
    }
    long expected = RestHeaders.revision(ifMatch);
    ChangeSettings.Repeat repeat = new ChangeSettings.Repeat(
        new IdempotencyKey(idempotencyKey), hashOf(uri, body, expected));
    return changeSettings
        .execute(new ChangeSettings.Command(new WorkspaceId(workspaceId),
            body.requiredEnabled(), body.chosenProvider(), expected, repeat))
        .flatMap(this::reply);
  }

  private static String hashOf(UriInfo uri, SettingsBody body, long expected) {
    String asked = body.enabled() + "\n" + body.provider() + "\n" + expected;
    return RequestHash.of("PUT", uri.getPath(),
        asked.getBytes(StandardCharsets.UTF_8));
  }

  private Uni<RestResponse<SettingsResponse>> reply(
      AssistanceSettings settings) {
    return spendOf(settings).map(summary -> reply(settings, summary));
  }

  private static RestResponse<SettingsResponse> reply(
      AssistanceSettings settings, ReadMonthlySpend.Summary summary) {
    return RestResponse.ResponseBuilder
        .ok(SettingsResponse.of(settings, summary))
        .header(RestHeaders.ETAG,
            RestHeaders.revisionEtag(settings.revision()))
        .build();
  }

  private Uni<ReadMonthlySpend.Summary> spendOf(AssistanceSettings settings) {
    return readSpend.execute(settings).onFailure()
        .invoke(failure -> LOG.warnf(failure,
            "Spend not read workspaceId=%s", settings.workspace().value()))
        .onFailure().recoverWithNull();
  }
}
