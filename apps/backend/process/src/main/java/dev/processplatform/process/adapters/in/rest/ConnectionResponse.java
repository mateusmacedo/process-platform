package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionSettings;

/**
 * A conexão como as rotas de conexão a devolvem (ADR 0044).
 *
 * <p>
 * NOTE: o segredo nunca sai: {@code secretConfigured} diz só se ele existe.
 * Os cabeçalhos são nulos quando não configurados, e
 * {@code allowedRecipientDomains} vem vazia quando não há restrição (e sempre
 * no HTTP); {@code revision} é a revisão gravada.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConnectionResponse(String connectionId, String workspaceId,
    String name, String type, String destination, int capacity,
    int ratePerMinute, @Schema(nullable = true) String idempotencyHeader,
    @Schema(nullable = true) String authHeader,
    List<String> allowedRecipientDomains, boolean secretConfigured,
    String createdAt, String updatedAt, long revision) {

  static ConnectionResponse of(Connection connection) {
    ConnectionSettings settings = connection.settings();
    return new ConnectionResponse(connection.id().value(),
        connection.workspace().value(), settings.name(),
        settings.type().value(), settings.destination(), settings.capacity(),
        settings.ratePerMinute(), settings.idempotencyHeader(),
        settings.authHeader(), settings.allowedRecipientDomains().values(),
        connection.secretConfigured(), connection.createdAt().toString(),
        connection.updatedAt().toString(), connection.revision());
  }
}
