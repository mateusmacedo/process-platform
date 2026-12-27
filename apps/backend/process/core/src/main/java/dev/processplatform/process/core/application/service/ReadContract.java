package dev.processplatform.process.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractReading;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.ServiceContracts;
import io.smallrye.mutiny.Uni;

/**
 * Lê o arquivo de contrato que a pessoa enviou para um processo; nada é
 * gravado. Sem operações escolhidas, devolve a lista delas; com elas, a
 * proposta. O exemplo de JSON não tem operações e já devolve a proposta.
 */
public final class ReadContract {

  /** O maior número de operações por importação. */
  static final int MAX_CHOSEN = 50;

  public record Command(WorkspaceId workspace, ProcessId process,
      ContractFile file, Set<String> operations) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(file, "file");
      operations = Set.copyOf(operations);
    }

    private boolean onlyLists() {
      return file.kind() == ContractFile.Kind.CONTRACT
          && operations.isEmpty();
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final ServiceContracts contracts;

  public ReadContract(Grants grants, Definitions definitions,
      ServiceContracts contracts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.contracts = Objects.requireNonNull(contracts, "contracts");
  }

  public Uni<ContractReading> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .map(found -> read(command));
  }

  private ContractReading read(Command command) {
    ContractFile file = command.file();
    file.requireReadableSize();
    if (command.onlyLists()) {
      return contracts.list(file);
    }
    requireReadableChoice(command.operations());
    return contracts.propose(file, command.operations());
  }

  private static void requireReadableChoice(Set<String> operations) {
    if (operations.size() > MAX_CHOSEN) {
      throw new InvalidContract(InvalidContract.Code.SELECTION_INVALID,
          "Escolha até " + MAX_CHOSEN + " operações por vez.");
    }
  }
}
