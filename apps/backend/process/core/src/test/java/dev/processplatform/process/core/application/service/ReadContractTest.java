package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractReading;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import io.smallrye.mutiny.Uni;

class ReadContractTest {

  private final Scenario scenario = new Scenario();
  private final FakeContracts contracts = new FakeContracts();
  private ProcessId process;

  @BeforeEach
  void createTheProcess() {
    process = scenario.create("Pedidos").definition().id();
  }

  private static ContractFile contract(String content) {
    return new ContractFile("estoque.yaml", content,
        ContractFile.Kind.CONTRACT);
  }

  private Uni<ContractReading> read(FakeGrants grants, ProcessId id,
      ContractFile file, Set<String> operations) {
    return new ReadContract(grants, scenario.definitions, contracts)
        .execute(new ReadContract.Command(WS, id, file, operations));
  }

  private InvalidContract refusalOf(ContractFile file,
      Set<String> operations) {
    Uni<ContractReading> reading = read(scenario.grants, process, file,
        operations);
    return assertThrows(InvalidContract.class, () -> await(reading));
  }

  private void assertNothingRead() {
    assertEquals(List.of(), contracts.listed);
    assertEquals(List.of(), contracts.proposed);
  }

  private static Set<String> keys(int count) {
    return IntStream.range(0, count).mapToObj(index -> "GET /" + index)
        .collect(Collectors.toSet());
  }

  @Test
  void listsTheOperationsForWhoCanOnlyReadProcesses() {
    FakeGrants reader = new FakeGrants().allow(WS, ProcessPermission.READ);
    ContractFile file = contract("openapi: 3.0.3");

    ContractReading reading = await(read(reader, process, file, Set.of()));

    assertSame(FakeContracts.INDEX, reading);
    assertEquals(List.of(file), contracts.listed);
    assertEquals(List.of(), contracts.proposed);
  }

  @Test
  void proposesTheChosenOperations() {
    ContractReading reading = await(read(scenario.grants, process,
        contract("openapi: 3.0.3"), Set.of("GET /produtos")));

    assertSame(FakeContracts.PROPOSAL, reading);
    assertEquals(List.of(Set.of("GET /produtos")), contracts.proposed);
    assertEquals(List.of(), contracts.listed);
  }

  @Test
  void proposesTheMessageOfAnExampleWithoutAChoice() {
    ContractFile example = new ContractFile("pedido.json", "{}",
        ContractFile.Kind.JSON_EXAMPLE);

    ContractReading reading = await(
        read(scenario.grants, process, example, Set.of()));

    assertSame(FakeContracts.PROPOSAL, reading);
    assertEquals(List.of(), contracts.listed);
  }

  @Test
  void refusesWhoCannotReadProcessesWithoutReadingTheFile() {
    FakeGrants manager = new FakeGrants().allow(WS,
        ProcessPermission.MANAGE_WORKSPACE);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(read(manager, process, contract("{}"), Set.of())));
    assertNothingRead();
  }

  @Test
  void refusesAProcessThatIsNotOfTheWorkspaceWithoutReadingTheFile() {
    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(read(scenario.grants,
        new ProcessId("p-none"), contract("{}"), Set.of())));
    assertNothingRead();
  }

  @Test
  void readsTheFileOfTheLargestSizeAndRefusesTheNextByte() {
    String largest = "a".repeat(ContractFile.MAX_BYTES);

    await(read(scenario.grants, process, contract(largest), Set.of()));
    InvalidContract refusal = refusalOf(contract(largest + "a"), Set.of());

    assertEquals(1, contracts.listed.size());
    assertEquals(InvalidContract.Code.TOO_LARGE, refusal.code());
    assertEquals("O arquivo tem mais de 2 MB.", refusal.getMessage());
  }

  @Test
  void countsTheSizeInBytesAndNotInCharacters() {
    String accented = "é".repeat(ContractFile.MAX_BYTES / 2 + 1);

    assertEquals(InvalidContract.Code.TOO_LARGE,
        refusalOf(contract(accented), Set.of()).code());
  }

  @Test
  void refusesMoreOperationsThanAnImportTakes() {
    await(read(scenario.grants, process, contract("{}"),
        keys(ReadContract.MAX_CHOSEN)));
    InvalidContract refusal = refusalOf(contract("{}"),
        keys(ReadContract.MAX_CHOSEN + 1));

    assertEquals(InvalidContract.Code.SELECTION_INVALID, refusal.code());
    assertEquals("Escolha até 50 operações por vez.", refusal.getMessage());
    assertEquals(1, contracts.proposed.size());
  }
}
