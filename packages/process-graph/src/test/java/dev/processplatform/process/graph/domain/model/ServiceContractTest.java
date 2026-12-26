package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ServiceContractTest {

  @Test
  void findsTheEndPointTheContractAndTheBindingOfAnOperation() {
    Declarations declarations = ContractGraphs.declarations();
    OperationDeclaration reserve = declarations
        .operation(ContractGraphs.RESERVE).orElseThrow();
    OperationDeclaration unbound = OperationGraphs.operation("o", "Avisar",
        "msg-reservar", null);

    assertEquals(Optional.of(ContractGraphs.CONNECTION), declarations
        .endPoint(ContractGraphs.END_POINT).orElseThrow().connection());
    assertEquals("API de estoque", declarations
        .serviceContract(ContractGraphs.CONTRACT).orElseThrow().name());
    assertEquals(ContractGraphs.CONTRACT,
        declarations.contractOf(reserve).orElseThrow().id());
    assertEquals(ContractGraphs.RESERVE_BINDING,
        declarations.bindingOf(reserve).orElseThrow().id());
    assertEquals(Optional.empty(), declarations.endPoint("nada"));
    assertEquals(Optional.empty(), declarations.serviceContract("nada"));
    assertEquals(Optional.empty(), declarations.contractOf(unbound));
    assertEquals(Optional.empty(), declarations.bindingOf(unbound));
  }

  @Test
  void aProcessThatOnlyDeclaresAnEndPointOrAContractIsNotEmpty() {
    Declarations onlyEndPoint = ContractGraphs.withContracts(
        Declarations.empty(), List.of(ContractGraphs.endPoint(null)),
        List.of());
    Declarations onlyContract = ContractGraphs.withContracts(
        Declarations.empty(), List.of(),
        List.of(ContractGraphs.contract("c")));

    assertFalse(onlyEndPoint.isEmpty());
    assertFalse(onlyContract.isEmpty());
  }

  @Test
  void addingACollaborationKeepsTheContracts() {
    Declarations declarations = ContractGraphs.declarations();

    Declarations declared = declarations.withCollaboration(new Collaboration(
        "col", "Compra", List.of(), List.of(), List.of(), Map.of()));

    assertEquals(declarations.endPoints(), declared.endPoints());
    assertEquals(declarations.serviceContracts(),
        declared.serviceContracts());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  void anEndPointWithABlankConnectionHasNone(String connectionId) {
    assertEquals(Optional.empty(),
        ContractGraphs.endPoint(connectionId).connection());
  }

  @Test
  void neitherTheContractNorTheBindingCarriesFreeContent() {
    ServiceContract contract = ContractGraphs.contract("c",
        new ServiceBinding("b", "k", ContractGraphs.reserving()));
    ServiceBinding binding = contract.bindings().getFirst();

    assertEquals(List.of(), contract.documentation());
    assertEquals(Map.of(), contract.extensionElements());
    assertEquals(List.of(), binding.documentation());
    assertEquals(Map.of(), binding.extensionElements());
  }

  @Test
  void anHttpBindingTellsItsFieldsItsPathAndItsErrors() {
    HttpBinding binding = ContractGraphs.reserving();

    assertEquals("http", binding.value());
    assertEquals("http.operation", binding.activityName());
    assertEquals(
        List.of(List.of("codigo"), List.of("deposito"), List.of("quantidade")),
        binding.inputPaths());
    assertEquals(List.of(List.of("reserva"), List.of("validade")),
        binding.outputPaths());
    assertEquals(List.of(ContractGraphs.OUT_OF_STOCK), binding.errorRefs());
    assertEquals(Set.of("codigo"), binding.pathParameters());
    assertEquals(
        List.of(ContractGraphs.in("deposito", HttpBinding.Place.QUERY,
            "warehouse-id")),
        binding.inputIn(HttpBinding.Place.QUERY));
    assertEquals(Set.of(), binding.repeatedFaults());
  }

  @Test
  void anHttpBindingTellsTheStatusesBoundTwice() {
    HttpBinding binding = ContractGraphs.http("/a", List.of(), List.of(),
        List.of(new HttpBinding.Fault("a", 404),
            new HttpBinding.Fault("b", 409),
            new HttpBinding.Fault("c", 409)));

    assertEquals(Set.of("409"), binding.repeatedFaults());
  }

  @ParameterizedTest
  @ValueSource(strings = {"Authorization", "cookie", "HOST", "Content-Type",
      "Content-Length", "Transfer-Encoding", "Connection", "traceparent",
      "tracestate", "Baggage", "Proxy-Authorization"})
  void theConnectionAndTheTraceOwnTheirHeaders(String header) {
    assertTrue(HttpBinding.isReservedHeader(header));
  }

  @Test
  void anyOtherHeaderBelongsToTheContract() {
    assertFalse(HttpBinding.isReservedHeader("X-Warehouse"));
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 399, 408, 429, 500})
  void aFaultIsOnlyADefinitiveRefusal(int status) {
    assertThrows(IllegalArgumentException.class,
        () -> new HttpBinding.Fault("e", status));
  }

  @Test
  void aSoapBindingTellsItsFieldsAndItsErrors() {
    SoapBinding binding = ContractGraphs.balance();

    assertEquals("soap", binding.value());
    assertEquals("soap.call", binding.activityName());
    assertEquals(List.of(List.of("codigo"), List.of("deposito")),
        binding.inputPaths());
    assertEquals(List.of(List.of("saldo")), binding.outputPaths());
    assertEquals(List.of(ContractGraphs.UNKNOWN_PRODUCT),
        binding.errorRefs());
    assertEquals(Set.of(), binding.repeatedFaults());
  }

  @Test
  void aDotInTheSoapPathGoesInsideAnObject() {
    SoapBinding binding = ContractGraphs.soap(
        List.of(ContractGraphs.part("pedido.numero", "Numero"),
            ContractGraphs.part("pedido.", "Pedido")),
        List.of());

    assertEquals(List.of(List.of("pedido", "numero"), List.of("pedido", "")),
        binding.inputPaths());
  }

  @Test
  void theSoapEnvelopeHasAPlaceForEachLevel() {
    assertEquals(
        List.of(List.of("cliente"), List.of("cliente", "nome"),
            List.of("cliente", "endereco"),
            List.of("cliente", "endereco", "cidade"), List.of("itens"),
            List.of("itens", "sku"), List.of("itens", "quantidade"),
            List.of("etiquetas")),
        ContractGraphs.balance()
            .placesOf(List.of(StructureGraphs.customer(),
                StructureGraphs.items(),
                StructureGraphs.texts("etiquetas", "Etiquetas"))));
  }

  @Test
  void theHttpCallTakesTheStructureWhole() {
    assertEquals(List.of(List.of("cliente"), List.of("itens")),
        ContractGraphs.reserving().placesOf(
            List.of(StructureGraphs.customer(), StructureGraphs.items())));
  }

  @Test
  void aSoapPartInsideAnotherComesRightAfterIt() {
    SoapBinding.Part customer = ContractGraphs.part("cliente", "Cliente");
    SoapBinding.Part name = ContractGraphs.part("cliente.nome", "Nome");
    SoapBinding.Part address = ContractGraphs.part("cliente.endereco",
        "Endereco");
    SoapBinding.Part city = ContractGraphs.part("cliente.endereco.cidade",
        "Cidade");
    SoapBinding.Part code = ContractGraphs.part("codigo", "Codigo");

    assertEquals(Set.of(),
        detachedIn(List.of(code, customer, address, city, name)));
    assertEquals(Set.of("cliente.nome"),
        detachedIn(List.of(customer, code, name)));
    assertEquals(Set.of("cliente.nome"), detachedIn(List.of(name, customer)));
    assertEquals(Set.of("cliente.endereco.cidade"),
        detachedIn(List.of(customer, address, name, city)));
    assertEquals(Set.of(), detachedIn(List.of(code, name)));
  }

  private static Set<String> detachedIn(List<SoapBinding.Part> input) {
    return ContractGraphs.soap(input, List.of()).detachedParts();
  }

  @Test
  void aSoapBindingWithoutAnAnswerHasNoOutputField() {
    SoapBinding binding = new SoapBinding(SoapBinding.Version.V1_2, null,
        new SoapBinding.Message(ContractGraphs.element("Avisar"), List.of()),
        null, List.of());

    assertEquals(List.of(), binding.outputPaths());
    assertEquals(Set.of(), binding.detachedParts());
  }

  @Test
  void aSoapBindingTellsTheFaultsBoundTwice() {
    SoapBinding binding = ContractGraphs.soap(List.of(),
        List.of(ContractGraphs.fault("a", "SemSaldo"),
            ContractGraphs.fault("b", "SemSaldo")));

    assertEquals(Set.of("SemSaldo"), binding.repeatedFaults());
  }

  @Test
  void readsTheMethodThePlaceAndTheVersionByTheirNames() {
    assertEquals(Optional.of(HttpBinding.Method.PATCH),
        HttpBinding.Method.fromValue("PATCH"));
    assertEquals(Optional.empty(), HttpBinding.Method.fromValue("TRACE"));
    assertEquals(Optional.of(HttpBinding.Place.HEADER),
        HttpBinding.Place.fromValue("header"));
    assertEquals(Optional.empty(), HttpBinding.Place.fromValue("cookie"));
    assertEquals(Optional.of(SoapBinding.Version.V1_2),
        SoapBinding.Version.fromValue("1.2"));
    assertEquals(Optional.empty(), SoapBinding.Version.fromValue("2.0"));
  }

  @Test
  void eachPlaceOfTheHttpCallCarriesWhatFitsIt() {
    HttpBinding json = ContractGraphs.reserving();
    HttpBinding form = new HttpBinding(HttpBinding.Method.POST, "/a",
        "application/x-www-form-urlencoded", List.of(), List.of(), List.of());
    ItemField text = ContractGraphs.text("codigo", true);
    ItemField texts = StructureGraphs.texts("etiquetas", "Etiquetas");

    for (HttpBinding.Place place : HttpBinding.Place.values()) {
      assertTrue(json.carries(place, text));
    }
    assertTrue(json.carries(HttpBinding.Place.BODY,
        StructureGraphs.customer()));
    assertTrue(json.carries(HttpBinding.Place.BODY, StructureGraphs.items()));
    assertTrue(json.carries(HttpBinding.Place.QUERY, texts));
    assertFalse(json.carries(HttpBinding.Place.QUERY,
        StructureGraphs.items()));
    assertFalse(json.carries(HttpBinding.Place.PATH, texts));
    assertFalse(json.carries(HttpBinding.Place.HEADER, texts));
    assertTrue(form.carries(HttpBinding.Place.BODY, texts));
    assertFalse(form.carries(HttpBinding.Place.BODY,
        StructureGraphs.customer()));
  }
}
