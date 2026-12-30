package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.board.core.application.service.ListAutomationTemplates;
import dev.processplatform.board.core.domain.model.AutomationTemplate;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** Os modelos pré-definidos de automação, para quem pode ler o workspace. */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Automation Templates Resource")
@Path("/v1/workspaces/{workspaceId}/automation-templates")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class AutomationTemplatesResource {

  private final ListAutomationTemplates listAutomationTemplates;

  AutomationTemplatesResource(ListAutomationTemplates listAutomationTemplates) {
    this.listAutomationTemplates = listAutomationTemplates;
  }

  @APIResponse(responseCode = "200", description = "Os modelos disponíveis",
      content = @Content(
          schema = @Schema(implementation = TemplatesResponse.class)))
  @GET
  public Uni<TemplatesResponse> list(
      @RestPath @NotBlank String workspaceId) {
    return listAutomationTemplates.execute(new WorkspaceId(workspaceId))
        .map(templates -> new TemplatesResponse(templates.stream()
            .map(TemplatesResponse.TemplateItem::of).toList()));
  }

  @Schema(description = "Os modelos pré-definidos de automação")
  public record TemplatesResponse(List<TemplateItem> items) {

    @Schema(description = "Um modelo: a chave, a descrição e a definição")
    public record TemplateItem(String key, String description, String name,
        AutomationBody definition) {

      static TemplateItem of(AutomationTemplate template) {
        var definition = template.definition();
        return new TemplateItem(template.key(), template.description(),
            definition.name(), new AutomationBody(definition.name(),
                definition.enabled(),
                AutomationBody.TriggerBody.of(definition.trigger()),
                definition.condition().orElse(null),
                definition.actions().stream()
                    .map(AutomationResponse::actionOf).toList()));
      }
    }
  }
}
