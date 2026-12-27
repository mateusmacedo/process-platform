package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.assertAccepted;
import static dev.processplatform.process.adapters.out.contract.Proposals.bindingOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.codesOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.list;
import static dev.processplatform.process.adapters.out.contract.Proposals.only;
import static dev.processplatform.process.adapters.out.contract.Proposals.placesOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.propose;
import static dev.processplatform.process.adapters.out.contract.Proposals.proposeAll;
import static dev.processplatform.process.adapters.out.contract.Proposals.refusalOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.requiredIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sun.net.httpserver.HttpServer;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ServiceContract;

class SwaggerContractsTest {

  private static final ContractFile SWAGGER = ContractFiles
      .contract(ContractFiles.SWAGGER_STOCK);
  private static final ContractFile OPEN_API = ContractFiles
      .contract(ContractFiles.YAML_30);

  private static final String OK = "responses: {'200': {description: ok}}";

  @Test
  void saysThatTheContractCameFromASwagger() {
    assertEquals(new ServiceContract.Source("swagger", "Estoque", "1.4"),
        list(SWAGGER).source());
  }

  @Test
  void proposesTheSameAsTheSameContractInOpenApi() {
    Declarations read = propose(SWAGGER, ContractFiles.RESERVE).declarations();
    Declarations expected = propose(OPEN_API, ContractFiles.RESERVE)
        .declarations();

    assertEquals(list(OPEN_API).operations(), list(SWAGGER).operations());
    assertEquals(expected.itemDefinitions(), read.itemDefinitions());
    assertEquals(expected.messages(), read.messages());
    assertEquals(expected.errors(), read.errors());
    assertEquals(expected.serviceContracts().getFirst().bindings(),
        read.serviceContracts().getFirst().bindings());
  }

  @Test
  void proposesWhatTheValidationAndTheDocumentAccept() {
    assertAccepted(propose(SWAGGER, ContractFiles.RESERVE));
  }

  @Test
  void repeatsNoSecretOfTheFile() {
    String read = list(SWAGGER).toString()
        + propose(SWAGGER, ContractFiles.RESERVE);

    assertFalse(read.contains(ContractFiles.SECRET), read);
  }

  @Test
  void tellsWhatDidNotFit() {
    List<String> codes = codesOf(
        propose(SWAGGER, ContractFiles.RESERVE).notices());

    assertTrue(
        codes.containsAll(List.of("auth-on-connection", "server-ignored",
            "field-renamed", "response-header-dropped",
            "default-response-dropped", "fault-status-dropped",
            "structure-not-carried")),
        codes::toString);
  }

  /** O 2.0 não tem marca de nulo; {@code x-nullable} é a extensão usual. */
  @Test
  void leavesTheFieldMarkedAsNullableOptional() {
    ContractProposal proposal = proposeAll(ContractFiles.withSwaggerPost("""
        parameters: [{name: corpo, in: body, schema: {type: object,
          required: [nome, apelido], properties: {
            nome: {type: string},
            apelido: {type: string, x-nullable: true}}}}]"""));

    assertEquals(List.of("nome"), requiredIn(proposal, "item-in-1"));
  }

  @Test
  void sendsAFormFieldByField() {
    ContractProposal proposal = proposeAll(ContractFiles.withSwaggerPost("""
        consumes: [application/x-www-form-urlencoded],
        parameters: [{name: nome, in: formData, type: string},
          {name: idade, in: formData, type: integer}]"""));

    assertEquals("application/x-www-form-urlencoded",
        bindingOf(proposal).contentType());
    assertEquals(List.of("nome body nome", "idade body idade"),
        placesOf(proposal));
    assertAccepted(proposal);
  }

  @Test
  void sendsTheListOfTheQueryWithTheNameRepeated() {
    ContractProposal proposal = proposeAll(ContractFiles
        .withSwaggerPost(listInTheQuery("collectionFormat: multi, ")));

    assertEquals(List.of("cor query cor"), placesOf(proposal));
    assertEquals(List.of(), proposal.notices());
    assertAccepted(proposal);
  }

  /** O padrão do 2.0 separa os valores por vírgula, ao contrário do 3. */
  @ParameterizedTest
  @ValueSource(strings = {"", "collectionFormat: csv, ",
      "collectionFormat: ssv, ", "collectionFormat: pipes, "})
  void dropsTheListThatIsNotRepeated(String format) {
    ContractProposal proposal = proposeAll(
        ContractFiles.withSwaggerPost(listInTheQuery(format)));

    assertEquals(List.of(), placesOf(proposal));
    assertEquals(List.of("structured-parameter-dropped"),
        codesOf(proposal.notices()));
  }

  @Test
  void callsNoAddressOfTheFile() throws IOException {
    AtomicInteger calls = new AtomicInteger();
    HttpServer outside = HttpServer.create(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    outside.createContext("/", exchange -> {
      calls.incrementAndGet();
      exchange.sendResponseHeaders(404, -1);
      exchange.close();
    });
    outside.start();
    try {
      ContractProposal proposal = proposeAll(
          ContractFiles.withSwaggerPost("""
              externalDocs: {url: '%1$s/docs'},
              responses: {'200': {description: ok,
                schema: {$ref: '%1$s/produto.json'}}}""".formatted(
              "http://localhost:" + outside.getAddress().getPort())));

      assertEquals(1, proposal.counts().externalReferences());
    } finally {
      outside.stop(0);
    }
    assertEquals(0, calls.get());
  }

  /** A referência que aponta para o disco de quem lê não é seguida. */
  @Test
  void readsNoFileThatTheContractPointsTo() {
    ContractProposal proposal = proposeAll(ContractFiles.withSwaggerPost("""
        responses: {'200': {description: ok,
          schema: {$ref: 'file:///etc/hostname'}}}"""));

    assertEquals(1, proposal.counts().externalReferences());
    assertEquals(List.of(), bindingOf(proposal).output());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "parameters: [{$ref: 'http://interno/p.json#/f'}], " + OK,
      "parameters: [{$ref: 'partes.json#/f'}], " + OK,
      "responses: {'200': {$ref: 'http://interno/r.json'}}",
      "responses: {'200': {$ref: './r.json'}}"})
  void listsWithTheReasonTheOperationThatDependsOnAnotherFile(String members) {
    ContractOperation operation = only(ContractFiles.withSwaggerPost(members));

    assertEquals("A operação depende de outro arquivo, que não é buscado.",
        operation.refusal());
  }

  @Test
  void leavesOutThePathThatIsInAnotherFile() {
    ContractFile file = ContractFiles.contract("""
        swagger: "2.0"
        info: {title: Loja, version: "1"}
        paths:
          /x: {get: {responses: {'200': {description: ok}}}}
          /y: {$ref: './y.json'}
        """);

    assertEquals(List.of("GET /x"),
        list(file).operations().stream().map(ContractOperation::sourceKey)
            .toList());
    assertEquals(List.of("path-dropped"), codesOf(list(file).notices()));
  }

  /** O parâmetro sem lugar some na leitura; a pessoa precisa saber. */
  @ParameterizedTest
  @ValueSource(strings = {"parameters: [{name: cor, type: string}], " + OK,
      "parameters: cor, " + OK, "summary: sem resposta"})
  void tellsWhatIsOutOfTheFormat(String members) {
    ContractFile file = ContractFiles.withSwaggerPost(members);

    assertEquals(List.of("out-of-format"), codesOf(list(file).notices()));
  }

  /** Nestes a biblioteca cai com uma exceção dela, e não com uma recusa. */
  @ParameterizedTest
  @ValueSource(strings = {"responses: {$ref: '#/responses/r'}",
      "responses: {'200': {description: ok, headers: {X-A: null}}}",
      "parameters: [{in: body, name: b, schema: {$ref: 7}}], " + OK})
  void refusesTheFileThatTheLibraryCannotRead(String members) {
    InvalidContract refused = refusalOf(
        ContractFiles.withSwaggerPost(members));

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertTrue(refused.getMessage().contains("Swagger 2.0"),
        refused::getMessage);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.2", "3.0", "''"})
  void refusesOtherVersions(String version) {
    ContractFile file = ContractFiles.contract("swagger: " + version);

    assertEquals(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
        refusalOf(file).code());
  }

  @Test
  void refusesTheFileWithoutOperations() {
    ContractFile file = ContractFiles
        .contract("{\"swagger\": \"2.0\", \"paths\": {}}");

    assertEquals(InvalidContract.Code.WITHOUT_OPERATIONS,
        refusalOf(file).code());
  }

  private static String listInTheQuery(String collectionFormat) {
    return "parameters: [{name: cor, in: query, type: array, "
        + collectionFormat + "items: {type: string}}], " + OK;
  }
}
