package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.Simulation;
import dev.processplatform.process.core.domain.model.SimulationResult;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StartPoint;
import io.smallrye.mutiny.Uni;

/**
 * Simula o desenho em edição sem gravar nada (ADR 0039): o pedido traz o
 * grafo, os dados de exemplo e todas as respostas já dadas, e a mesma
 * entrada dá sempre a mesma saída. Só pede a permissão de leitura.
 *
 * <p>
 * NOTE: o processo precisa existir no workspace, mas o desenho simulado é o
 * do pedido, e não o do rascunho, na semântica corrente, a que a próxima
 * publicação grava. A simulação recusa por dentro (resposta
 * que não serve, desenho que não começa) devolvendo o resultado com os
 * problemas; só a permissão e o processo falham o {@code Uni}. Quem simula
 * conta como quem iniciou a execução.
 */
public final class SimulateProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      ProcessDocument document, Map<String, Map<String, Object>> input,
      List<RunEvent> answers, StartPoint start) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(document, "document");
      Objects.requireNonNull(input, "input");
      Objects.requireNonNull(start, "start");
      answers = List.copyOf(answers);
    }

    /** O pedido que não escolhe o Início. */
    public Command(WorkspaceId workspace, ProcessId process,
        ProcessDocument document, Map<String, Map<String, Object>> input,
        List<RunEvent> answers) {
      this(workspace, process, document, input, answers,
          StartPoint.unchosen());
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Versions versions;
  private final Simulation simulation;

  public SimulateProcess(Grants grants, Definitions definitions,
      Versions versions, Simulation simulation) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.simulation = Objects.requireNonNull(simulation, "simulation");
  }

  public Uni<SimulationResult> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process())
            .flatMap(found -> CalledVersions.ofAllLevels(versions,
                command.workspace(), command.document().graph()))
            .map(published -> simulation.run(command.document().graph(),
                command.start(), command.input(), command.answers(), published,
                Semantics.CURRENT, granted.person().value())));
  }
}
