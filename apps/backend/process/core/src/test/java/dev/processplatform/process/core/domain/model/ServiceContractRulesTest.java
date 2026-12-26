package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.CONTRACT;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.END_POINT;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.OUT_OF_STOCK;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.RESERVE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.RESERVE_BINDING;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.STOCK;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.declaring;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.http;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.in;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.out;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.withContracts;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.HttpBinding.Place;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;
import dev.processplatform.process.graph.domain.model.StructureGraphs;

/** O contrato importado e o vínculo de cada operação, código por código. */
class ServiceContractRulesTest {

  private static final String PATH = "/produtos/{codigo}/reservas";
  private static final List<HttpBinding.InputField> INPUT = ContractGraphs
      .reserving().input();
  private static final List<HttpBinding.OutputField> OUTPUT = ContractGraphs
      .reserving().output();
  private static final List<HttpBinding.Fault> FAULTS = ContractGraphs
      .reserving().faults();

  private static WorkspaceConnections workspace() {
    ConnectionSettings settings = new ConnectionSettings("Estoque",
        ConnectionType.HTTP, "https://estoque.example.com",
        ConnectionSettings.DEFAULT_CAPACITY, null, null, 60,
        RecipientDomains.none());
    return WorkspaceConnections.of(List.of(Connection.create(
        new ConnectionId(ContractGraphs.CONNECTION), new WorkspaceId("w-1"),
        settings, false, Instant.parse("2026-12-26T12:00:00Z"))));
  }

  private static List<ValidationIssue> of(Declarations declarations) {
    return ServiceContractRules.of(declarations, workspace());
  }

  private static ValidationIssue only(List<ValidationIssue> issues) {
    assertEquals(1, issues.size(), () -> keys(issues).toString());
    return issues.getFirst();
  }

  private static void assertOnly(String key, Severity severity, String message,
      List<ValidationIssue> issues) {
    ValidationIssue found = only(issues);
    assertEquals(key, found.key());
    assertEquals(severity, found.severity());
    assertEquals(message, found.message());
  }

  @Test
  void acceptsAnImportedContractAndAProcessWithoutOne() {
    assertEquals(List.of(), of(ContractGraphs.declarations()));
    assertEquals(List.of(), of(OperationGraphs.declarations()));
    assertEquals(List.of(), of(Declarations.empty()));
  }

  @Test
  void acceptsAnInterfaceOfAContractWithAnOperationWrittenByHand() {
    Declarations declared = ContractGraphs.declarations();

    assertEquals(List.of(),
        of(ContractGraphs.withInterface(declared, ContractGraphs
            .stock(CONTRACT, ContractGraphs.reserveOperation(null)))));
  }

  @Test
  void refusesAnInterfaceOfAnUnknownContractOnce() {
    Declarations declared = ContractGraphs.withInterface(
        ContractGraphs.declarations(), ContractGraphs.stock("nada",
            ContractGraphs.reserveOperation(RESERVE_BINDING)));

    assertOnly("unknown-implementation:" + STOCK, Severity.ERROR,
        "A interface \"Estoque\" refere um contrato que não existe.",
        of(declared));
  }

  @ParameterizedTest
  @ValueSource(strings = {"nada", "bd-de-outro"})
  void refusesAnOperationOfABindingThatIsNotInItsContract(String binding) {
    Declarations declared = ContractGraphs.declarations();
    ServiceContract other = ContractGraphs.contract("outro",
        new ServiceBinding("bd-de-outro", "k", ContractGraphs.reserving()));
    Declarations two = withContracts(declared, declared.endPoints(),
        List.of(declared.serviceContracts().getFirst(), other));

    assertOnly("unknown-implementation:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" refere um vínculo que o contrato da "
            + "interface não tem.",
        of(ContractGraphs.withInterface(two, ContractGraphs.stock(CONTRACT,
            ContractGraphs.reserveOperation(binding)))));
  }

  @Test
  void refusesABindingWhenTheInterfaceHasNoContract() {
    Declarations declared = ContractGraphs.withInterface(
        ContractGraphs.declarations(), ContractGraphs.stock(null,
            ContractGraphs.reserveOperation(RESERVE_BINDING)));

    assertEquals("unknown-implementation:" + RESERVE,
        only(of(declared)).key());
  }

  @Test
  void requiresTheEndPointOfTheContract() {
    Declarations declared = ContractGraphs.declarations();

    assertOnly("unknown-endpoint:" + CONTRACT, Severity.ERROR,
        "O contrato \"API de estoque\" precisa de um ponto de acesso que "
            + "exista.",
        of(withContracts(declared, List.of(), declared.serviceContracts())));
  }

  @Test
  void warnsThatTheEndPointHasNoConnection() {
    Declarations declared = ContractGraphs.declarations();

    assertOnly("endpoint-connection-missing:" + END_POINT, Severity.WARNING,
        "O ponto de acesso \"Estoque\" está sem conexão.",
        of(withContracts(declared, List.of(ContractGraphs.endPoint(null)),
            declared.serviceContracts())));
  }

  @Test
  void warnsThatTheConnectionOfTheEndPointLeftTheWorkspace() {
    Declarations declared = ContractGraphs.declarations();

    assertOnly("endpoint-connection-unknown:" + END_POINT, Severity.WARNING,
        "O ponto de acesso \"Estoque\" usa uma conexão que não existe mais no "
            + "workspace.",
        ServiceContractRules.of(declared, WorkspaceConnections.none()));
  }

  @Test
  void requiresAPlaceForEachFieldOfTheTwoMessages() {
    HttpBinding binding = http(PATH, INPUT.subList(0, 2),
        OUTPUT.subList(0, 1), FAULTS);

    assertOnly("binding-field-without-place:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" tem campos sem lugar na chamada: "
            + "quantidade, validade.",
        of(declaring(binding)));
  }

  @Test
  void refusesAPlaceForAFieldThatTheMessageDoesNotHave() {
    HttpBinding binding = http(PATH,
        List.of(INPUT.get(0), INPUT.get(1), INPUT.get(2),
            in("codigo.interno", Place.QUERY, "interno")),
        List.of(OUTPUT.get(0), OUTPUT.get(1), out("lote", "lot")), FAULTS);

    assertOnly("binding-unknown-field:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" dá lugar a campos que as mensagens "
            + "dela não têm: codigo.interno, lote.",
        of(declaring(binding)));
  }

  @Test
  void refusesASoapPathThatTheMessageDoesNotHave() {
    List<ValidationIssue> issues = of(declaring(ContractGraphs.soap(
        List.of(ContractGraphs.part("codigo", "Codigo"),
            ContractGraphs.part("deposito", "Deposito"),
            ContractGraphs.part("codigo.interno", "Interno")),
        List.of())));

    assertEquals("binding-unknown-field:" + ContractGraphs.BALANCE,
        only(issues).key());
  }

  @Test
  void requiresTheParametersOfThePathToMatchItsFields() {
    HttpBinding binding = http("/produtos/{sku}/reservas/{ano}",
        List.of(in("codigo", Place.PATH, "sku"),
            in("quantidade", Place.PATH, "quantity"), INPUT.get(1)),
        OUTPUT, FAULTS);

    assertOnly("binding-path-mismatch:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" tem um caminho que não combina com "
            + "os campos dele: ano, quantity.",
        of(declaring(binding)));
  }

  @Test
  void requiresTheFieldOfThePathToBeRequired() {
    HttpBinding binding = http("/depositos/{deposito}/produtos/{codigo}",
        List.of(INPUT.get(0), in("deposito", Place.PATH, "deposito"),
            INPUT.get(2)),
        OUTPUT, FAULTS);

    assertOnly("binding-optional-path-field:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" leva no caminho campos que não são "
            + "obrigatórios: deposito.",
        of(declaring(binding)));
  }

  @Test
  void refusesAHeaderOfTheConnectionOrOfThePlatform() {
    HttpBinding binding = http(PATH,
        List.of(INPUT.get(0), in("deposito", Place.HEADER, "Authorization"),
            in("quantidade", Place.HEADER, "X-Quantity")),
        OUTPUT, FAULTS);

    assertOnly("binding-reserved-header:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" escreve cabeçalhos reservados à "
            + "conexão ou à plataforma: Authorization.",
        of(declaring(binding)));
  }

  @Test
  void refusesAFaultOfAnErrorThatTheOperationDoesNotDeclare() {
    HttpBinding binding = http(PATH, INPUT, OUTPUT,
        List.of(new HttpBinding.Fault(OUT_OF_STOCK, 409),
            new HttpBinding.Fault(ContractGraphs.UNKNOWN_PRODUCT, 404),
            new HttpBinding.Fault("nada", 410)));

    assertOnly("binding-fault-error:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" liga falhas a erros que ela não "
            + "declara ou que não têm código: Produto inexistente, nada.",
        of(declaring(binding)));
  }

  @Test
  void refusesAFaultOfAnErrorWithoutACode() {
    Declarations declared = ContractGraphs.withErrors(
        ContractGraphs.declarations(),
        ContractGraphs.error(OUT_OF_STOCK, " ", " "),
        ContractGraphs.error(ContractGraphs.UNKNOWN_PRODUCT, "Produto",
            ContractGraphs.UNKNOWN_PRODUCT_CODE));

    assertOnly("binding-fault-error:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" liga falhas a erros que ela não "
            + "declara ou que não têm código: err-sem-saldo.",
        of(declared));
  }

  @Test
  void refusesTheSameFieldInTwoPlaces() {
    HttpBinding binding = http(PATH,
        Stream.concat(INPUT.stream(), Stream.of(new HttpBinding.InputField(
            INPUT.getLast().field(), Place.HEADER, "X-Outro"))).toList(),
        OUTPUT, FAULTS);

    ValidationIssue issue = only(of(declaring(binding)));

    assertEquals("binding-repeated-place:" + RESERVE, issue.key());
    assertTrue(issue.message().contains(INPUT.getLast().field()));
  }

  @ParameterizedTest
  @CsvSource({"HEADER,X-Codigo,x-codigo", "QUERY,q,q", "BODY,a,a",
      "BODY,'',a"})
  void refusesTwoFieldsInTheSamePlace(Place place, String one, String other) {
    Declarations declared = ContractGraphs.withReserveInput(
        declaring(http("/reservas", List.of(in("codigo", place, one),
            in("lote", place, other)), OUTPUT, FAULTS)),
        ContractGraphs.text("codigo", true),
        ContractGraphs.text("lote", true));

    assertOnly("binding-repeated-place:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" dá mais de um lugar ao mesmo campo "
            + "ou o mesmo lugar a mais de um campo: codigo, lote.",
        of(declared));
  }

  @Test
  void refusesTheSameStatusInTwoErrors() {
    HttpBinding binding = http(PATH, INPUT, OUTPUT,
        List.of(new HttpBinding.Fault(OUT_OF_STOCK, 409),
            new HttpBinding.Fault(OUT_OF_STOCK, 409)));

    assertOnly("binding-repeated-fault:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" liga a mesma falha a mais de um "
            + "erro: 409.",
        of(declaring(binding)));
  }

  @Test
  void refusesTheSameFaultElementInTwoErrors() {
    List<ValidationIssue> issues = of(declaring(ContractGraphs.soap(
        ContractGraphs.balance().input().parts(),
        List.of(
            ContractGraphs.fault(ContractGraphs.UNKNOWN_PRODUCT, "Falha"),
            ContractGraphs.fault(ContractGraphs.UNKNOWN_PRODUCT, "Falha")))));

    assertEquals("binding-repeated-fault:" + ContractGraphs.BALANCE,
        only(issues).key());
  }

  @Test
  void acceptsObjectsAndListsWhereTheCallCarriesThem() {
    HttpBinding binding = http(PATH,
        List.of(INPUT.get(0), in("cliente", Place.BODY, "customer"),
            in("itens", Place.BODY, "items"),
            in("etiquetas", Place.QUERY, "tag")),
        List.of(out("itens", "")), FAULTS);
    Declarations declared = ContractGraphs.withReserveOutput(
        ContractGraphs.withReserveInput(declaring(binding),
            ContractGraphs.text("codigo", true), StructureGraphs.customer(),
            StructureGraphs.items(),
            StructureGraphs.texts("etiquetas", "Etiquetas")),
        StructureGraphs.items());

    assertEquals(List.of(), of(declared));
  }

  @Test
  void refusesObjectsAndListsWhereTheCallDoesNotCarryThem() {
    HttpBinding binding = http(PATH,
        List.of(INPUT.get(0), in("cliente", Place.HEADER, "X-Customer"),
            in("itens", Place.QUERY, "items")),
        OUTPUT, FAULTS);
    Declarations declared = ContractGraphs.withReserveInput(
        declaring(binding), ContractGraphs.text("codigo", true),
        StructureGraphs.customer(), StructureGraphs.items());

    assertOnly("binding-structure-misplaced:" + RESERVE, Severity.ERROR,
        "A operação \"Reservar produto\" põe objetos ou listas onde a "
            + "chamada não os leva: cliente, itens.",
        of(declared));
  }

  @Test
  void theSoapEnvelopeTakesObjectsAndListsWithAPartForEachLevel() {
    Declarations declared = withStructures(
        ContractGraphs.part("cliente", "Cliente"),
        ContractGraphs.part("cliente.nome", "Nome"),
        ContractGraphs.part("cliente.endereco", "Endereco"),
        ContractGraphs.part("cliente.endereco.cidade", "Cidade"),
        ContractGraphs.part("itens", "Item"),
        ContractGraphs.part("itens.sku", "Sku"),
        ContractGraphs.part("itens.quantidade", "Quantidade"));

    assertEquals(List.of(), of(declared));
  }

  @Test
  void refusesTheSoapStructureWithoutThePartOfALevel() {
    Declarations declared = withStructures(
        ContractGraphs.part("cliente.nome", "Nome"),
        ContractGraphs.part("cliente.endereco", "Endereco"),
        ContractGraphs.part("cliente.endereco.cidade", "Cidade"),
        ContractGraphs.part("itens", "Item"),
        ContractGraphs.part("itens.sku", "Sku"));

    assertOnly("binding-field-without-place:" + ContractGraphs.BALANCE,
        Severity.ERROR,
        "A operação \"Consultar saldo\" tem campos sem lugar na chamada: "
            + "cliente, itens.quantidade.",
        of(declared));
  }

  @Test
  void refusesTheSoapPartAwayFromTheStructureThatWrapsIt() {
    Declarations declared = withStructures(
        ContractGraphs.part("itens", "Item"),
        ContractGraphs.part("cliente", "Cliente"),
        ContractGraphs.part("cliente.nome", "Nome"),
        ContractGraphs.part("cliente.endereco", "Endereco"),
        ContractGraphs.part("cliente.endereco.cidade", "Cidade"),
        ContractGraphs.part("itens.sku", "Sku"),
        ContractGraphs.part("itens.quantidade", "Quantidade"));

    assertOnly("binding-structure-misplaced:" + ContractGraphs.BALANCE,
        Severity.ERROR,
        "A operação \"Consultar saldo\" põe objetos ou listas onde a "
            + "chamada não os leva: itens.sku, itens.quantidade.",
        of(declared));
  }

  private static Declarations withStructures(SoapBinding.Part... parts) {
    return ContractGraphs.withBalanceInput(
        declaring(ContractGraphs.soap(List.of(parts), List.of())),
        StructureGraphs.customer(), StructureGraphs.items());
  }

  @Test
  void theContractsShareTheIdsOfTheOtherDefinitions() {
    Declarations declared = ContractGraphs.declarations();
    ServiceContract repeated = ContractGraphs.contract(OUT_OF_STOCK,
        new ServiceBinding(END_POINT, "k", ContractGraphs.reserving()));
    Graph graph = Graph.empty().withDeclarations(withContracts(declared,
        declared.endPoints(),
        List.of(declared.serviceContracts().getFirst(), repeated)));

    List<ValidationIssue> issues = DeclarationRules.of(graph);

    assertEquals(List.of("duplicate-declaration-id:" + OUT_OF_STOCK,
        "duplicate-declaration-id:" + END_POINT), keys(issues));
  }

  @Test
  void theValidatorChecksTheContractsOfTheProcess() {
    Graph graph = Graph.empty()
        .withDeclarations(ContractGraphs.declarations());
    GraphValidator validator = new GraphValidator(new FakeExpressions());

    assertEquals(Severity.WARNING, issue(validator.validate(graph),
        "endpoint-connection-unknown:" + END_POINT).severity());
  }
}
