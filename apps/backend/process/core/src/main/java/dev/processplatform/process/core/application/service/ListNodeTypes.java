package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.graph.domain.model.NodeType;
import dev.processplatform.process.graph.domain.model.NodeTypes;
import io.smallrye.mutiny.Uni;

/** O catálogo dos 18 tipos de nó, com portas e campos de configuração. */
public final class ListNodeTypes {

  public record Command(WorkspaceId workspace) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;

  public ListNodeTypes(Grants grants) {
    this.grants = Objects.requireNonNull(grants, "grants");
  }

  public Uni<List<NodeType>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .map(granted -> NodeTypes.all());
  }
}
