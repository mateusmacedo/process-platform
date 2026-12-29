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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceContract;

class OpenApiContractsTest {

  private static final ContractFile YAML_30 = ContractFiles
      .contract(ContractFiles.YAML_30);
  private static final ContractFile JSON_31 = ContractFiles
      .contract(ContractFiles.JSON_31);

  private static final String BODY = "{post: {requestBody: {content:"
      + " {application/json: {schema: %s}}}}}";

  @Test
  void listsTheOperationsWithoutTheirStructures() {
    ContractIndex index = list(YAML_30);

    assertEquals(new ServiceContract.Source("openapi", "Estoque", "1.4"),
        index.source());
    assertEquals(ContractFiles.RESERVE, only(YAML_30).sourceKey());
    assertEquals("Reservar produto", only(YAML_30).name());
    assertEquals("http", only(YAML_30).transport());
    assertNull(only(YAML_30).refusal());
  }

  @Test
  void proposesTheCallWithThePlaceOfEveryField() {
    ContractProposal proposal = propose(YAML_30, ContractFiles.RESERVE);
    HttpBinding binding = bindingOf(proposal);

    assertEquals(HttpBinding.Method.POST, binding.method());
    assertEquals("/produtos/{produtoId}/reservas", binding.path());
    assertEquals("application/json", binding.contentType());
    assertEquals(
        List.of("produtoId path produtoId", "X_Pedido header X-Pedido",
            "canal query canal", "quantidade body quantidade",
            "observacao body observacao"),
        placesOf(proposal));
    assertEquals(List.of(new HttpBinding.OutputField("reserva", "reserva")),
        binding.output());
    assertEquals(List.of(new HttpBinding.Fault("error-1-409", 409)),
        binding.faults());
  }

  @Test
  void namesTheMessagesAndTheErrorsAfterTheOperation() {
    ContractProposal proposal = propose(YAML_30, ContractFiles.RESERVE);
    ErrorDeclaration error = proposal.declarations().errors().getFirst();

    assertEquals(
        List.of("Reservar produto: pedido", "Reservar produto: resposta"),
        proposal.declarations().messages().stream()
            .map(MessageDeclaration::name).toList());
    assertEquals("Reservar produto: Produto sem saldo", error.name());
    assertEquals("reservar_produto_409", error.errorCode());
  }

  /** O nulo do 3.0 é uma marca; o do 3.1, um tipo. Os dois são opcionais. */
  @Test
  void leavesTheFieldThatAcceptsNullOptional() {
    assertEquals(List.of("produtoId", "quantidade"),
        requiredIn(propose(YAML_30, ContractFiles.RESERVE), "item-in-1"));
    assertEquals(List.of("produtoId", "quantidade"),
        requiredIn(propose(JSON_31, ContractFiles.RESERVE), "item-in-1"));
  }

  @Test
  void proposesWhatTheValidationAndTheDocumentAccept() {
    assertAccepted(propose(YAML_30, ContractFiles.RESERVE));
    assertAccepted(propose(JSON_31, ContractFiles.RESERVE));
  }

  /**
   * WHY: a biblioteca reescreve o esquema do 3.0 ao ler. O conversor precisa do
   * que está no arquivo, inclusive onde o caminho tem barra e til.
   */
  @ParameterizedTest
  @ValueSource(strings = {"3.0.3", "3.1.0"})
  void givesTheConverterTheSchemaAsItIsInTheFile(String version) {
    JsonNode document = ContractText.parse("""
        {"openapi": "%s", "info": {"title": "Loja", "version": "1"},
         "paths": {"/a~b/x": {"post": {
          "requestBody": {"content": {"application/json": {"schema": {
           "allOf": [{"$ref": "#/components/schemas/Base"}],
           "properties": {"tipo": {"enum": ["a"]}}}}}},
          "responses": {"200": {"content": {"application/json": {
           "schema": {"$ref": "#/components/schemas/Base"}}}}}}}},
         "components": {"schemas": {"Base": {"type": "object",
          "properties": {"nome": {"type": "string"}}}}}}
        """.formatted(version));
    JsonNode operation = document.at("/paths/~1a~0b~1x/post");
    JsonNode sent = operation
        .at("/requestBody/content/application~1json/schema");
    String asWritten = sent.toString();

    ServiceOperation read = (ServiceOperation) OpenApiContracts
        .read(ContractFiles.contract(""), document).operations().getFirst();

    assertSame(sent, read.request().schema());
    assertEquals(asWritten, read.request().schema().toString());
    assertSame(
        operation.at("/responses/200/content/application~1json/schema"),
        read.response().schema());
  }

  @Test
  void repeatsNoSecretOfTheFile() {
    String index = list(YAML_30).toString() + list(JSON_31);
    String proposal = propose(YAML_30, ContractFiles.RESERVE).toString()
        + propose(JSON_31, ContractFiles.RESERVE);

    assertFalse(index.contains(ContractFiles.SECRET), index);
    assertFalse(proposal.contains(ContractFiles.SECRET), proposal);
    assertFalse(proposal.contains("7391"), proposal);
  }

  @Test
  void tellsWhatDidNotFit() {
    List<String> codes = codesOf(
        propose(YAML_30, ContractFiles.RESERVE).notices());

    assertTrue(
        codes.containsAll(List.of("auth-on-connection", "server-ignored",
            "field-renamed", "response-header-dropped",
            "default-response-dropped", "fault-status-dropped",
            "structure-not-carried")),
        codes::toString);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          parameters: [{name: s, in: cookie, schema: {type: string}}] | cookie-parameter-dropped
          parameters: [{name: Authorization, in: header, schema: {type: string}}] | reserved-header-dropped
          parameters: [{name: Accept, in: header, schema: {type: string}}] | reserved-header-dropped
          parameters: [{name: id, in: path, required: true, schema: {type: string}}] | path-parameter-dropped
          parameters: [{name: f, in: query, content: {application/json: {}}}] | structured-parameter-dropped
          parameters: [{name: f, in: query, explode: false, schema: {type: array, items: {type: string}}}] | structured-parameter-dropped
          parameters: [{name: f, in: query, style: spaceDelimited, schema: {type: array, items: {type: string}}}] | structured-parameter-dropped
          parameters: [{name: f, in: query, style: pipeDelimited, schema: {type: array, items: {type: string}}}] | structured-parameter-dropped
          parameters: [{name: f, in: query, style: deepObject, schema: {type: object, properties: {a: {type: string}}}}] | structured-parameter-dropped
          parameters: [{name: f, in: query, schema: {type: array, items: {type: object, properties: {a: {type: string}}}}}] | structured-parameter-dropped
          parameters: [{name: f, in: header, schema: {type: array, items: {type: string}}}] | structured-parameter-dropped
          servers: [{url: https://outro.exemplo.com}] | server-ignored
          security: [{oauth: []}] | auth-not-covered
          responses: {'200': {content: {text/html: {}}}} | other-content-type-dropped
          responses: {'200': {content: {application/json: {}}}, '201': {content: {application/json: {}}}} | success-response-dropped
          responses: {'429': {description: Muitos pedidos}} | fault-status-dropped
          """)
  void warnsAboutWhatTheOperationLoses(String members, String code) {
    ContractProposal proposal = proposeAll(ContractFiles.withGet(members));

    assertTrue(codesOf(proposal.notices()).contains(code),
        () -> proposal.notices().toString());
    assertAccepted(proposal);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          requestBody: {content: {multipart/form-data: {}}} | multipart/form-data
          requestBody: {$ref: 'https://outro.exemplo.com/corpo.yaml'} | outro arquivo
          requestBody: {$ref: '#/components/requestBodies/Nenhum'} | não foi achada
          parameters: [{name: f, in: query, required: true, content: {application/json: {}}}] | obrigatório
          parameters: [{name: f, in: query, required: true, explode: false, schema: {type: array, items: {type: string}}}] | nome repetido
          parameters: [{name: f, in: query, required: true, style: deepObject, schema: {type: object, properties: {a: {type: string}}}}] | obrigatório
          parameters: [{name: f, in: query, required: true, schema: {oneOf: [{type: string}]}}] | obrigatório
          parameters: [{name: 'a b', in: header, schema: {type: string}}] | cabeçalho
          responses: {'200': {$ref: 'respostas.yaml#/Ok'}} | outro arquivo
          """)
  void listsTheOperationThatCannotBeChosenWithTheReason(String members,
      String reason) {
    ContractFile file = ContractFiles.withGet(members);

    assertTrue(only(file).refusal().contains(reason), only(file).refusal());
    assertEquals(InvalidContract.Code.SELECTION_INVALID,
        assertThrows(InvalidContract.class, () -> propose(file, "GET /x"))
            .code());
  }

  @Test
  void refusesTheRequiredFieldThatPointsOutsideTheFile() {
    ContractFile file = ContractFiles.withPath("/x", BODY.formatted(
        "{type: object, required: [c], properties: {c: {$ref: 'c.json'}}}"));

    assertTrue(only(file).refusal().contains("\"c\""), only(file).refusal());
  }

  /** NOTE: o estado da falha está no arquivo, mesmo com o corpo dela fora. */
  @Test
  void keepsTheErrorOfTheFailureThatPointsOutsideTheFile() {
    ContractProposal proposal = proposeAll(ContractFiles
        .withGet("responses: {'404': {$ref: 'erros.yaml#/NaoAchado'}}"));

    assertEquals(List.of(new HttpBinding.Fault("error-1-404", 404)),
        bindingOf(proposal).faults());
    assertEquals(1, proposal.counts().externalReferences());
    assertAccepted(proposal);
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
      ContractProposal proposal = proposeAll(ContractFiles.withGet("""
          servers: [{url: '%1$s'}], externalDocs: {url: '%1$s/docs'},
          parameters: [{name: f, in: query, schema: {$ref: '%1$s/f.json'}}],
          responses: {'404': {$ref: '%1$s/erros.yaml#/NaoAchado'}}"""
          .formatted("http://localhost:" + outside.getAddress().getPort())));

      assertEquals(2, proposal.counts().externalReferences());
    } finally {
      outside.stop(0);
    }
    assertEquals(0, calls.get());
  }

  @Test
  void leavesOutTheMethodsAndThePathsThatCannotBeCalled() {
    ContractFile file = ContractFiles.contract("""
        openapi: 3.1.0
        info: {title: Loja, version: "1"}
        paths:
          /x: {get: {}, options: {}, trace: {}}
          /y: {$ref: 'caminhos.yaml#/y'}
          /z: {$ref: '#/components/pathItems/Z'}
        components: {pathItems: {Z: {delete: {}}}}
        """);
    ContractIndex index = list(file);

    assertEquals(List.of("GET /x", "DELETE /z"), index.operations().stream()
        .map(ContractOperation::sourceKey).toList());
    assertEquals(List.of("method-not-supported", "path-dropped"),
        codesOf(index.notices()));
  }

  @Test
  void givesDifferentFieldsToTheSameNameInDifferentPlaces() {
    ContractProposal proposal = proposeAll(
        ContractFiles.withPath("/x/{id}", """
            {put: {parameters: [
              {name: id, in: path, required: true, schema: {type: string}},
              {name: id, in: query, schema: {type: string}}],
             requestBody: {content: {application/json: {schema: {
              type: object, properties: {id: {type: string}}}}}}}}"""));

    assertEquals(List.of("id path id", "id_2 query id", "id_3 body id"),
        placesOf(proposal));
    assertAccepted(proposal);
  }

  @Test
  void sendsTheBodyThatIsNotAnObjectAsOneField() {
    ContractProposal proposal = proposeAll(ContractFiles.withPath("/x",
        BODY.formatted("{type: array, items: {type: string}}")));

    assertEquals(List.of("corpo body "), placesOf(proposal));
    assertAccepted(proposal);
  }

  @Test
  void sendsAFormFieldByField() {
    ContractProposal proposal = proposeAll(ContractFiles.withPath("/x", """
        {post: {requestBody: {content: {application/x-www-form-urlencoded: {
          schema: {type: object, properties: {
            nome: {type: string},
            cores: {type: array, items: {type: string}},
            tamanhos: {type: array, items: {type: string}},
            casa: {type: object, properties: {rua: {type: string}}}}},
          encoding: {cores: {style: form}, tamanhos: {explode: false}}}}}}}
        """));

    assertEquals("application/x-www-form-urlencoded",
        bindingOf(proposal).contentType());
    assertEquals(List.of("nome body nome", "cores body cores"),
        placesOf(proposal));
    assertEquals(
        List.of("structured-parameter-dropped",
            "structured-parameter-dropped"),
        codesOf(proposal.notices()));
    assertAccepted(proposal);
  }

  /** O padrão do OpenAPI repete o nome do parâmetro para cada valor. */
  @ParameterizedTest
  @ValueSource(strings = {"", "style: form, ", "explode: true, ",
      "style: form, explode: true, "})
  void sendsTheListOfTheQueryWithTheNameRepeated(String style) {
    ContractProposal proposal = proposeAll(
        ContractFiles.withGet("parameters: [{name: cor, in: query, " + style
            + "schema: {type: array, items: {type: string}}}]"));

    assertEquals(List.of("cor query cor"), placesOf(proposal));
    assertEquals(List.of(), proposal.notices());
    assertAccepted(proposal);
  }

  @Test
  void carriesObjectsAndListsInTheJsonBodies() {
    ContractProposal proposal = proposeAll(ContractFiles.withPath("/x", """
        {post: {
          requestBody: {content: {application/json: {schema: {
            $ref: '#/components/schemas/Pedido'}}}},
          responses: {'201': {content: {application/json: {schema: {
            $ref: '#/components/schemas/Pedido'}}}}}}}
        components: {schemas: {Pedido: {type: object, properties: {
          cliente: {type: object, properties: {nome: {type: string}}},
          itens: {type: array, items: {type: object, properties: {
            sku: {type: string}}}},
          etiquetas: {type: array, items: {type: string}}}}}}
        """));

    assertEquals(
        List.of("cliente body cliente", "itens body itens",
            "etiquetas body etiquetas"),
        placesOf(proposal));
    assertEquals(3, bindingOf(proposal).output().size());
    assertEquals(List.of(), proposal.notices());
    assertAccepted(proposal);
  }

  @Test
  void readsNoAnswerFromAHead() {
    ContractProposal proposal = proposeAll(ContractFiles.withPath("/x",
        "{head: {responses: {'200': {content: {application/json: {schema:"
            + " {type: object, properties: {a: {type: string}}}}}}}}}"));

    assertEquals(List.of(), bindingOf(proposal).output());
    assertEquals(List.of(), proposal.notices());
  }

  @Test
  void usesTheNameOfTheFileWhenItHasNoTitle() {
    ContractFile file = ContractFiles
        .contract(
            "{\"openapi\": \"3.1.0\", \"paths\": {\"/x\": {\"get\": {}}}}");

    assertEquals("estoque.yaml", list(file).source().title());
    assertAccepted(proposeAll(file));
  }

  @ParameterizedTest
  @ValueSource(strings = {"3.2.0", "2.0", "4", "''"})
  void refusesOtherVersions(String version) {
    ContractFile file = ContractFiles.contract("openapi: " + version);

    assertEquals(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
        refusalOf(file).code());
  }

  @Test
  void refusesTheFileWithoutOperations() {
    assertEquals(InvalidContract.Code.WITHOUT_OPERATIONS,
        refusalOf(ContractFiles.contract("openapi: 3.1.0")).code());
  }

  @Test
  void refusesTheFileWithTooManyOperations() {
    String paths = IntStream.rangeClosed(0, ContractIndex.MAX_OPERATIONS)
        .mapToObj(number -> "  /x" + number + ": {get: {}}")
        .collect(Collectors.joining("\n"));

    assertEquals(InvalidContract.Code.TOO_MANY_OPERATIONS, refusalOf(
        ContractFiles.contract("openapi: 3.1.0\npaths:\n" + paths)).code());
  }

  @Test
  void refusesTheOperationThatIsNotInTheFile() {
    assertEquals(InvalidContract.Code.SELECTION_INVALID,
        assertThrows(InvalidContract.class,
            () -> propose(YAML_30, ContractFiles.RESERVE, "GET /outra"))
            .code());
  }

  /** O contrato deste serviço, um arquivo de verdade escrito por outra mão. */
  @Test
  void readsTheContractOfThisService() throws IOException {
    ContractFile file = ContractFiles
        .contract(Files.readString(Path.of("openapi/openapi.yaml")));
    ContractProposal proposal = proposeAll(file);

    assertEquals("process", proposal.source().title());
    assertNotNull(list(file).operations().getFirst().name());
    assertFalse(
        proposal.declarations().interfaces().getFirst().operations().isEmpty());
    assertAccepted(proposal);
  }
}
