package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.process.core.application.service.ConvertSchema;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: a conversão lê só o texto que vem no pedido, não grava nada e não
 * depende de um processo; por isso ela é do workspace e pede a permissão de
 * leitura.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/schema-conversions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class SchemaConversionsResource {

  private final ConvertSchema convertSchema;

  SchemaConversionsResource(ConvertSchema convertSchema) {
    this.convertSchema = convertSchema;
  }

  @APIResponse(responseCode = "200",
      description = "A estrutura tirada do JSON Schema e o que não coube nela",
      content = @Content(schema = @Schema(
          implementation = SchemaConversionResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só converte o esquema enviado; não grava nada")
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<SchemaConversionResponse> convert(
      @RestPath @NotBlank String workspaceId,
      @NotNull @Valid SchemaConversionRequest request) {
    return convertSchema
        .execute(new ConvertSchema.Command(new WorkspaceId(workspaceId),
            request.schema()))
        .map(SchemaConversionResponse::of);
  }
}
