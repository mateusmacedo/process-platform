package dev.processplatform.assistance.adapters.out.rest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ActivityCatalog;
import dev.processplatform.rest.errors.UnansweredQueries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * Lê o catálogo no {@code process} com o token de quem fez o pedido e guarda
 * de cada atividade só o que a proposta usa.
 */
@ApplicationScoped
public class ActivityCatalogAdapter implements ActivityCatalog {

  private static final int FORBIDDEN = 403;
  private static final String NUMBER = "number";
  private static final Map<String, String> FIELD_TYPES = Map.of("string",
      "text", NUMBER, NUMBER, "integer", NUMBER, "boolean", "checkbox");

  private final ProcessClient client;
  private final JsonWebToken token;

  ActivityCatalogAdapter(@RestClient ProcessClient client,
      JsonWebToken token) {
    this.client = client;
    this.token = token;
  }

  @Override
  public Uni<List<CatalogActivity>> in(WorkspaceId workspace) {
    String caller = "Bearer " + token.getRawToken();
    return UnansweredQueries
        .askedAgain("process",
            () -> client.activityTypes(caller, workspace.value()))
        .onFailure(WebApplicationException.class)
        .transform(ActivityCatalogAdapter::translated)
        .map(catalog -> catalog.items().stream()
            .map(ActivityCatalogAdapter::activityOf).toList());
  }

  private static Throwable translated(WebApplicationException failure) {
    return failure.getResponse().getStatus() == FORBIDDEN
        ? AssistanceError.forbidden()
        : failure;
  }

  private static CatalogActivity activityOf(ProcessClient.ActivityType type) {
    return new CatalogActivity(type.name() + ".v" + type.version(),
        type.title(), type.description() == null ? "" : type.description(),
        type.contract() != null, inputsOf(type.input()));
  }

  private static List<CatalogActivity.Input> inputsOf(JsonNode schema) {
    Set<String> required = new HashSet<>();
    schema.path("required").forEach(name -> required.add(name.asText()));
    List<CatalogActivity.Input> inputs = new ArrayList<>();
    schema.path("properties").fields()
        .forEachRemaining(property -> inputs.add(inputOf(property.getKey(),
            property.getValue(), required.contains(property.getKey()))));
    return inputs;
  }

  private static CatalogActivity.Input inputOf(String key, JsonNode shape,
      boolean required) {
    List<String> options = new ArrayList<>();
    shape.path("enum").forEach(option -> options.add(option.asText()));
    return new CatalogActivity.Input(key, shape.path("title").asText(key),
        shape.path("description").asText(""),
        options.isEmpty() ? typeOf(shape) : "choice", required, options);
  }

  private static String typeOf(JsonNode shape) {
    if ("date".equals(shape.path("format").asText())) {
      return "date";
    }
    return FIELD_TYPES.getOrDefault(shape.path("type").asText(),
        CatalogActivity.STRUCTURED);
  }
}
