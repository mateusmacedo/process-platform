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

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;

class PostmanContractsTest {

  private static final String CREATE = "POST /clientes/{cliente}/pedidos";
  private static final String ENTER = "POST /{versao}/entrar";

  /** Uma coleção da versão dada, com os itens dados. */
  private static ContractFile collection(String version, String items) {
    return ContractFiles.contract("""
        {"info": {"name": "Loja", "schema":
          "https://schema.getpostman.com/json/collection/%s/collection.json"},
         "item": [%s]}
        """.formatted(version, items));
  }

  private static ContractFile withRequest(String request) {
    return collection("v2.1.0",
        "{\"name\": \"Chamar\", \"request\": " + request + "}");
  }

  @Test
  void listsTheRequestsOfTheFolders() {
    ContractFile file = ContractFiles.contract(ContractFiles.POSTMAN_21);

    assertEquals(new ServiceContract.Source("postman", "Loja", null),
        list(file).source());
    assertEquals(List.of(CREATE, ENTER), list(file).operations().stream()
        .map(ContractOperation::sourceKey).toList());
    assertEquals(List.of("Criar pedido", "Entrar"), list(file).operations()
        .stream().map(ContractOperation::name).toList());
  }

  @Test
  void proposesTheCallFromTheExamples() {
    ContractProposal proposal = propose(
        ContractFiles.contract(ContractFiles.POSTMAN_21), CREATE);

    assertEquals(
        List.of("origem query origem", "X_Canal header X-Canal",
            "cliente path cliente", "sku body sku",
            "quantidade body quantidade"),
        placesOf(proposal));
    assertEquals(List.of("cliente"), requiredIn(proposal, "item-in-1"));
    assertEquals(List.of(), requiredIn(proposal, "item-out-1"));
    assertEquals(List.of(new HttpBinding.OutputField("pedido", "pedido")),
        bindingOf(proposal).output());
    assertEquals(List.of(new HttpBinding.Fault("error-1-409", 409)),
        bindingOf(proposal).faults());
    assertAccepted(proposal);
  }

  @Test
  void proposesTheFormWithTheVariableOfThePath() {
    ContractProposal proposal = propose(
        ContractFiles.contract(ContractFiles.POSTMAN_21), ENTER);

    assertEquals("/{versao}/entrar", bindingOf(proposal).path());
    assertEquals("application/x-www-form-urlencoded",
        bindingOf(proposal).contentType());
    assertAccepted(proposal);
  }

  @Test
  void keepsOnlyTheNamesOfTheCollection() {
    ContractFile file = ContractFiles.contract(ContractFiles.POSTMAN_21);
    String read = list(file).toString() + proposeAll(file);

    assertFalse(read.contains(ContractFiles.SECRET), read);
  }

  @Test
  void tellsTheAuthenticationToSetInTheConnection() {
    ContractProposal proposal = proposeAll(
        ContractFiles.contract(ContractFiles.POSTMAN_21));

    assertTrue(
        proposal.notices().getFirst().message().contains("\"X-Loja\""),
        () -> proposal.notices().toString());
    assertTrue(
        codesOf(proposal.notices()).containsAll(
            List.of("auth-on-connection", "server-ignored", "value-dropped",
                "reserved-header-dropped", "field-renamed")),
        () -> proposal.notices().toString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"v2.0.0", "v2.1.0"})
  void readsTheAddressAsATextOrInParts(String version) {
    ContractFile file = collection(version, """
        {"request": "https://loja.exemplo.com:8443/pedidos/:id?pagina=1#fim"},
        {"request": {"url": {"path": ["itens", {"value": ":id"}]}}},
        {"request": {"url": "{{base}}/lojas/{{loja}}"}},
        {"request": {"url": {"path": "/notas"}}},
        {"request": "{{base}}"}""");

    assertEquals(
        List.of("GET /pedidos/{id}", "GET /itens/{id}", "GET /lojas/{loja}",
            "GET /notas", "GET /"),
        list(file).operations().stream().map(ContractOperation::sourceKey)
            .toList());
    assertAccepted(proposeAll(file));
  }

  @Test
  void addsTheNameToTheKeyThatRepeats() {
    ContractFile file = collection("v2.1.0", """
        {"name": "Um", "request": "{{base}}/x"},
        {"name": "Dois", "request": "{{base}}/x"},
        {"name": "Dois", "request": "{{base}}/x"},
        {"name": "Outro", "request": "{{base}}/y"}""");

    assertEquals(
        List.of("GET /x (Um)", "GET /x (Dois)", "GET /x (Dois) 2", "GET /y"),
        list(file).operations().stream().map(ContractOperation::sourceKey)
            .toList());
    assertAccepted(proposeAll(file));
  }

  @Test
  void readsTheBodyWithAVariableOutsideTheQuotes() {
    ContractProposal proposal = proposeAll(withRequest("""
        {"method": "POST", "url": "{{base}}/x", "body": {"mode": "raw",
         "raw": "{\\"id\\": {{id}}, \\"nome\\": \\"{{nome}}\\"}"}}"""));

    assertEquals(List.of("nome body nome"), placesOf(proposal));
    assertTrue(codesOf(proposal.notices()).contains("type-not-supported"));
    assertAccepted(proposal);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          {"mode": "formdata", "formdata": []} | formdata
          {"mode": "graphql", "graphql": {}} | graphql
          {"mode": "file"} | file
          {"mode": "raw", "raw": "<pedido/>"} | não é um JSON
          """)
  void listsTheRequestThatCannotBeChosenWithTheReason(String body,
      String reason) {
    ContractOperation operation = only(withRequest(
        "{\"method\": \"POST\", \"url\": \"{{base}}/x\", \"body\": " + body
            + "}"));

    assertTrue(operation.refusal().contains(reason), operation.refusal());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          "auth": {"type": "bearer", "bearer": {"token": "s3gr3d0"}} | auth-on-connection
          "auth": {"type": "basic", "basic": []} | auth-on-connection
          "auth": {"type": "apikey", "apikey": {"key": "X-A", "in": "header"}} | auth-on-connection
          "auth": {"type": "apikey", "apikey": {"key": "a", "in": "query"}} | auth-not-covered
          "auth": {"type": "oauth2", "oauth2": []} | auth-not-covered
          "header": "X-Um: s3gr3d0" | field-renamed
          "header": [{"key": "{{nome}}", "value": "s3gr3d0"}] | variable-name-dropped
          """)
  void readsOnlyTheNamesOfWhatHoldsASecret(String member, String code) {
    ContractProposal proposal = proposeAll(
        withRequest("{\"url\": \"{{base}}/x\", " + member + "}"));

    assertTrue(codesOf(proposal.notices()).contains(code),
        () -> proposal.notices().toString());
    assertFalse(proposal.toString().contains(ContractFiles.SECRET));
    assertAccepted(proposal);
  }

  @Test
  void leavesOutTheMethodThatCannotBeCalled() {
    ContractFile file = collection("v2.1.0", """
        {"request": {"method": "COPY", "url": "{{base}}/x"}},
        {"request": "{{base}}/y"}""");

    assertEquals("GET /y", only(file).sourceKey());
    assertTrue(codesOf(list(file).notices()).contains("method-not-supported"));
  }

  @Test
  void refusesTheOtherVersionsOfTheCollection() {
    InvalidContract refused = refusalOf(collection("v3.0.0", ""));

    assertEquals(InvalidContract.Code.FORMAT_NOT_SUPPORTED, refused.code());
    assertTrue(refused.getMessage().contains("2.1"), refused::getMessage);
  }

  @Test
  void refusesTheEmptyCollection() {
    assertEquals(InvalidContract.Code.WITHOUT_OPERATIONS,
        refusalOf(collection("v2.1.0", "")).code());
  }
}
