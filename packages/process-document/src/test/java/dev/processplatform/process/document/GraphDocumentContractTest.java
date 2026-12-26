package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;

class GraphDocumentContractTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String DECLARATIONS = "declarations";
  private static final String END_POINTS = "endPoints";
  private static final String CONTRACTS = "serviceContracts";
  private static final String NAMESPACE = "urn:estoque";

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[
         {"id":"Error_reservar409","name":"Reservar: sem saldo",
          "errorCode":"reservar_produto_409"},
         {"id":"Error_produtoInexistente","name":"Produto inexistente",
          "errorCode":"produto_inexistente"}],
        "eventDefinitions":[],
        "messages":[
         {"id":"Message_reservarEntrada","name":"estoque.reservar"},
         {"id":"Message_reservarSaida","name":"estoque.reservado"}],
        "endPoints":[
         {"id":"EndPoint_estoque","name":"Estoque",
          "connectionId":"con-7f3a",
          "documentation":[{"text":"O estoque da matriz."}],
          "extensionElements":{"equipe":"logística"}},
         {"id":"EndPoint_vazio"}],
        "serviceContracts":[
         {"id":"Contract_estoque","name":"API de estoque",
          "source":{"format":"openapi","title":"Estoque","version":"2.3.0"},
          "endPointRef":"EndPoint_estoque",
          "bindings":[
           {"id":"Binding_reservar",
            "sourceKey":"POST /produtos/{codigo}/reservas",
            "transport":"http",
            "http":{"method":"POST","path":"/produtos/{codigo}/reservas",
             "contentType":"application/json",
             "input":[
              {"field":"codigo","in":"path","name":"codigo"},
              {"field":"deposito","in":"query","name":"warehouse-id"},
              {"field":"quantidade","in":"body","name":"quantity"}],
             "output":[
              {"field":"reserva","name":"reservationId"},
              {"field":"validade","name":"expiresAt"}],
             "faults":[{"errorRef":"Error_reservar409","status":409}]}},
           {"id":"Binding_consultarSaldo",
            "sourceKey":"SaldoPort.ConsultarSaldo",
            "transport":"soap",
            "soap":{"version":"1.1","action":"urn:estoque/ConsultarSaldo",
             "input":{
              "element":{"name":"ConsultarSaldo","namespace":"urn:estoque"},
              "parts":[
               {"path":"codigo","name":"Codigo","namespace":"urn:estoque"},
               {"path":"deposito","name":"Deposito",
                "namespace":"urn:estoque"}]},
             "output":{
              "element":{"name":"ConsultarSaldoResponse",
               "namespace":"urn:estoque"},
              "parts":[
               {"path":"saldo","name":"Saldo","namespace":"urn:estoque"}]},
             "faults":[
              {"errorRef":"Error_produtoInexistente",
               "element":{"name":"ProdutoInexistente",
                "namespace":"urn:estoque"}}]}}]}],
        "interfaces":[
         {"id":"Interface_estoque","name":"Estoque",
          "implementationRef":"Contract_estoque",
          "operations":[
           {"id":"Operation_reservar","name":"Reservar produto",
            "implementationRef":"Binding_reservar",
            "inMessageRef":"Message_reservarEntrada",
            "outMessageRef":"Message_reservarSaida",
            "errorRefs":["Error_reservar409"]}]}]},
       "graph":{"nodes":[],"edges":[]}}
      """;

  private static Declarations read(String document) throws Exception {
    return GraphDocument.read(JSON.readTree(document)).graph()
        .declarations();
  }

  /** O documento com o contrato dado no lugar do que ele tem. */
  private static JsonNode withContract(String contract) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) document.get(DECLARATIONS)).set(CONTRACTS,
        JSON.readTree("[" + contract + "]"));
    return document;
  }

  /** Um contrato de um vínculo só, com os membros dele escritos por inteiro. */
  private static String contractOf(String binding) {
    return "{\"id\":\"c\",\"name\":\"C\",\"source\":{\"format\":\"openapi\"},"
        + "\"endPointRef\":\"EndPoint_estoque\",\"bindings\":[{\"id\":\"b\","
        + "\"sourceKey\":\"k\"," + binding + "}]}";
  }

  private static String refusalOf(JsonNode document) {
    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document));
    return error.getMessage();
  }

  private static String formatRefusal(String path) {
    return "O documento do processo não tem o formato esperado em " + path
        + ".";
  }

  @Test
  void readsWhereTheContractCameFromAndTheEndPointThatServesIt()
      throws Exception {
    Declarations declarations = read(DOCUMENT);

    ServiceContract contract = declarations
        .serviceContract("Contract_estoque").orElseThrow();
    EndPointDeclaration endPoint = declarations
        .endPoint(contract.endPointRef()).orElseThrow();
    assertEquals("API de estoque", contract.name());
    assertEquals(new ServiceContract.Source("openapi", "Estoque", "2.3.0"),
        contract.source());
    assertEquals(Optional.of("con-7f3a"), endPoint.connection());
    assertEquals(Map.of("equipe", "logística"), endPoint.extensionElements());
    assertEquals("O estoque da matriz.",
        endPoint.documentation().get(0).text());
  }

  @Test
  void anEndPointNeedsOnlyItsId() throws Exception {
    Declarations declarations = read(DOCUMENT);

    assertEquals(new EndPointDeclaration("EndPoint_vazio", null, null,
        List.of(), Map.of()),
        declarations.endPoint("EndPoint_vazio").orElseThrow());
  }

  @Test
  void readsTheHttpBindingThatTheOperationPointsTo() throws Exception {
    Declarations declarations = read(DOCUMENT);
    OperationDeclaration operation = declarations
        .operation("Operation_reservar").orElseThrow();

    ServiceBinding binding = declarations.bindingOf(operation).orElseThrow();

    assertEquals("Contract_estoque", declarations
        .declaredInterface("Interface_estoque").orElseThrow()
        .implementationRef());
    assertEquals(new ServiceBinding("Binding_reservar",
        "POST /produtos/{codigo}/reservas",
        new HttpBinding(HttpBinding.Method.POST,
            "/produtos/{codigo}/reservas", "application/json",
            List.of(
                new HttpBinding.InputField("codigo", HttpBinding.Place.PATH,
                    "codigo"),
                new HttpBinding.InputField("deposito",
                    HttpBinding.Place.QUERY, "warehouse-id"),
                new HttpBinding.InputField("quantidade",
                    HttpBinding.Place.BODY, "quantity")),
            List.of(new HttpBinding.OutputField("reserva", "reservationId"),
                new HttpBinding.OutputField("validade", "expiresAt")),
            List.of(new HttpBinding.Fault("Error_reservar409", 409)))),
        binding);
  }

  @Test
  void readsTheSoapBindingWithItsPartsInOrder() throws Exception {
    Declarations declarations = read(DOCUMENT);

    ServiceBinding binding = declarations
        .serviceContract("Contract_estoque").orElseThrow().bindings().get(1);

    assertEquals(new SoapBinding(SoapBinding.Version.V1_1,
        "urn:estoque/ConsultarSaldo",
        new SoapBinding.Message(element("ConsultarSaldo"),
            List.of(new SoapBinding.Part("codigo", element("Codigo")),
                new SoapBinding.Part("deposito", element("Deposito")))),
        new SoapBinding.Message(element("ConsultarSaldoResponse"),
            List.of(new SoapBinding.Part("saldo", element("Saldo")))),
        List.of(new SoapBinding.Fault("Error_produtoInexistente",
            element("ProdutoInexistente")))),
        binding.transport());
  }

  private static SoapBinding.ElementName element(String name) {
    return new SoapBinding.ElementName(name, NAMESPACE);
  }

  @Test
  void writesTheSameContractsBack() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "\"transport\":\"http\",\"http\":{\"method\":\"GET\",\"path\":\"/a\","
          + "\"input\":[],\"output\":[{\"field\":\"itens\",\"name\":\"\"}],"
          + "\"faults\":[]}",
      "\"transport\":\"soap\",\"soap\":{\"version\":\"1.2\",\"input\":{"
          + "\"element\":{\"name\":\"Avisar\"},\"parts\":[{\"path\":\"a.b\","
          + "\"name\":\"B\"}]},\"faults\":[]}"})
  void writesBackABindingWithoutTheOptionalMembers(String binding)
      throws Exception {
    JsonNode original = withContract(contractOf(binding));
    GraphDocument document = GraphDocument.read(original);

    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesNoMemberForAProcessWithoutAnImportedContract() throws Exception {
    ObjectNode source = (ObjectNode) JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get(DECLARATIONS))
        .remove(List.of(END_POINTS, CONTRACTS, "interfaces"));
    GraphDocument without = GraphDocument.read(source);

    JsonNode written = without.toJson(without.graph());

    assertEquals(source, written);
    assertFalse(written.get(DECLARATIONS).has(END_POINTS));
    assertFalse(written.get(DECLARATIONS).has(CONTRACTS));
  }

  @Test
  void emptiesTheMembersTheDocumentAlreadyHad() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations onlyErrors = new Declarations(List.of(),
        document.graph().declarations().errors(), List.of());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(onlyErrors))
        .get(DECLARATIONS);

    assertEquals(JSON.readTree("[]"), written.get(END_POINTS));
    assertEquals(JSON.readTree("[]"), written.get(CONTRACTS));
  }

  @ParameterizedTest
  @ValueSource(strings = {"value", "default", "example", "outro"})
  void refusesAnInputFieldThatCarriesAnythingBesidesNameAndPlace(
      String member) throws Exception {
    JsonNode document = withContract(contractOf(
        "\"transport\":\"http\",\"http\":{\"method\":\"POST\","
            + "\"path\":\"/a\",\"input\":[{\"field\":\"a\",\"in\":\"header\","
            + "\"name\":\"X-Api-Key\",\"" + member + "\":\"segredo\"}]}"));

    String refusal = refusalOf(document);

    assertEquals(formatRefusal("declarations.serviceContracts[0].bindings[0]"
        + ".http.input[0]." + member), refusal);
  }

  @ParameterizedTest
  @ValueSource(strings = {"value", "default", "example", "outro"})
  void refusesASoapPartThatCarriesAnythingBesidesPathAndElement(
      String member) throws Exception {
    JsonNode document = withContract(contractOf(
        "\"transport\":\"soap\",\"soap\":{\"version\":\"1.1\",\"input\":{"
            + "\"element\":{\"name\":\"A\"},\"parts\":[{\"path\":\"a\","
            + "\"name\":\"A\",\"" + member + "\":\"segredo\"}]}}"));

    String refusal = refusalOf(document);

    assertEquals(formatRefusal("declarations.serviceContracts[0].bindings[0]"
        + ".soap.input.parts[0]." + member), refusal);
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "\"transport\":\"grpc\" | transport",
      "\"transport\":\"http\" | http",
      "\"transport\":\"http\",\"http\":{\"method\":\"TRACE\"} | http.method",
      "\"transport\":\"http\",\"http\":{\"method\":\"GET\",\"path\":\"/a\"},"
          + "\"soap\":{} | soap",
      "\"transport\":\"http\",\"http\":{\"method\":\"GET\",\"path\":\"/a\","
          + "\"server\":\"https://estoque\"} | http.server",
      "\"transport\":\"http\",\"http\":{\"method\":\"GET\",\"path\":\"/a\","
          + "\"input\":[{\"field\":\"a\",\"in\":\"cookie\",\"name\":\"a\"}]}"
          + " | http.input[0].in",
      "\"transport\":\"soap\",\"soap\":{\"version\":\"2.0\"} | soap.version",
      "\"transport\":\"soap\",\"soap\":{\"version\":\"1.1\"} | soap.input"})
  void refusesABindingOutOfShapeNamingWhereItIs(String binding, String path)
      throws Exception {
    JsonNode document = withContract(contractOf(binding));

    String refusal = refusalOf(document);

    assertEquals(formatRefusal(
        "declarations.serviceContracts[0].bindings[0]." + path), refusal);
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 399, 408, 429, 500, 503})
  void refusesAFaultWhoseStatusIsNotADefinitiveRefusal(int status)
      throws Exception {
    JsonNode document = withContract(contractOf(
        "\"transport\":\"http\",\"http\":{\"method\":\"GET\",\"path\":\"/a\","
            + "\"faults\":[{\"errorRef\":\"e\",\"status\":" + status
            + "}]}"));

    String refusal = refusalOf(document);

    assertEquals(formatRefusal("declarations.serviceContracts[0].bindings[0]"
        + ".http.faults[0].status"), refusal);
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(delimiter = '|', value = {
      "{\"endPoints\":[{\"name\":\"a\"}]} | endPoints[0].id",
      "{\"endPoints\":[{\"id\":\"a\",\"address\":\"https://a\"}]}"
          + " | endPoints[0].address",
      "{\"serviceContracts\":{}} | serviceContracts",
      "{\"serviceContracts\":[{\"id\":\"a\",\"name\":\"b\"}]}"
          + " | serviceContracts[0].source",
      "{\"serviceContracts\":[{\"id\":\"a\",\"name\":\"b\","
          + "\"extensionElements\":{\"token\":\"x\"}}]}"
          + " | serviceContracts[0].extensionElements"})
  void refusesContractsOutOfShapeNamingWhereTheyAre(String declarations,
      String path) throws Exception {
    ObjectNode document = (ObjectNode) JSON.readTree(DOCUMENT);
    document.set(DECLARATIONS, JSON.readTree(declarations));

    String refusal = refusalOf(document);

    assertEquals(formatRefusal("declarations." + path), refusal);
  }
}
