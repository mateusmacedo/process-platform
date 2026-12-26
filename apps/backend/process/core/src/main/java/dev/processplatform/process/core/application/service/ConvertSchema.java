package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.SchemaConverter;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import io.smallrye.mutiny.Uni;

/**
 * Converte um JSON Schema trazido de fora na estrutura de um item de dados,
 * para quem lê processos no workspace; nada é gravado.
 */
public final class ConvertSchema {

  public record Command(WorkspaceId workspace, String schema) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(schema, "schema");
    }
  }

  private final Grants grants;
  private final SchemaConverter converter;

  public ConvertSchema(Grants grants, SchemaConverter converter) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.converter = Objects.requireNonNull(converter, "converter");
  }

  public Uni<SchemaConversion> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .map(granted -> converter.convert(command.schema()));
  }
}
