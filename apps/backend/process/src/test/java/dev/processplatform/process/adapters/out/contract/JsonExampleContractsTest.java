package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.assertAccepted;
import static dev.processplatform.process.adapters.out.contract.Proposals.codesOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.fieldsOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.propose;
import static dev.processplatform.process.adapters.out.contract.Proposals.requiredIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ServiceContract;

class JsonExampleContractsTest {

  private static ContractProposal read(String content) {
    return propose(ContractFiles.example(content));
  }

  private static List<String> namesIn(ContractProposal proposal) {
    return fieldsOf(proposal, "item-1").stream().map(ItemField::name).toList();
  }

  @Test
  void proposesOneMessageNamedAfterTheFileAndNoService() {
    ContractProposal proposal = read(ContractFiles.JSON_EXAMPLE);

    assertEquals(new ServiceContract.Source("json-example", "pedido-novo",
        null), proposal.source());
    assertEquals("pedido-novo",
        proposal.declarations().messages().getFirst().name());
    assertEquals(List.of(), proposal.declarations().interfaces());
    assertEquals(List.of(), proposal.declarations().serviceContracts());
    assertEquals(new ContractProposal.Counts(0, 0, 0), proposal.counts());
    assertAccepted(proposal);
  }

  @Test
  void readsAPlainExample() {
    ContractProposal proposal = read(
        "{\"nome\": \"Ana\", \"idade\": 30, \"ativa\": true}");

    assertEquals(List.of("nome", "idade", "ativa"),
        requiredIn(proposal, "item-1"));
    assertEquals(List.of("value-dropped"), codesOf(proposal.notices()));
    assertAccepted(proposal);
  }

  @Test
  void readsAListOfSimpleValues() {
    ContractProposal proposal = read("{\"linhas\": [\"a\", \"b\"]}");

    assertEquals(List.of("linhas"), namesIn(proposal));
    assertEquals(List.of("value-dropped"), codesOf(proposal.notices()));
    assertAccepted(proposal);
  }

  /** Só é obrigatório o que aparece em todos os itens da lista. */
  @Test
  void joinsTheFieldsOfTheObjectsInAList() {
    assertEquals(ContractText.parseJson("""
        {"type": ["object"], "properties": {"itens": {"type": ["array"],
         "items": {"type": ["object"], "properties": {
          "sku": {"type": ["string"]}, "preco": {"type": ["number"]},
          "nota": {"type": ["string", "null"]}}, "required": ["sku"]}}},
         "required": ["itens"]}
        """), JsonExampleSchema.of(ContractText.parseJson("""
        {"itens": [{"sku": "a", "preco": 1}, {"sku": "b", "nota": "x"},
         {"sku": "c", "nota": null}]}
        """)));
  }

  /** WHY: a entrada externa já aceita objeto dentro dos valores. */
  @Test
  void readsAnExampleWithAnObject() {
    ContractProposal proposal = read(
        "{\"cliente\": {\"nome\": \"Ana\", \"uf\": \"SP\"}}");

    assertEquals(List.of("cliente"), requiredIn(proposal, "item-1"));
    assertAccepted(proposal);
  }

  @Test
  void warnsAboutTheFieldsThatDoNotFit() {
    ContractProposal proposal = read(
        "{\"cep-novo\": \"1\", \"nada\": null, \"misto\": [1, \"a\"]}");

    assertEquals(List.of("cep_novo"), namesIn(proposal));
    assertEquals(Set.of("type-not-supported", "list-item-not-supported",
        "field-renamed", "value-dropped"),
        Set.copyOf(codesOf(proposal.notices())));
    assertAccepted(proposal);
  }

  @Test
  void keepsAsManyFieldsAsTheStructureHolds() {
    String fields = IntStream.range(0, 40)
        .mapToObj(number -> "\"c" + number + "\": 1")
        .collect(Collectors.joining(","));

    assertEquals(30, namesIn(read("{" + fields + "}")).size());
  }

  @Test
  void keepsNoValueOfTheExample() {
    String proposal = read(ContractFiles.JSON_EXAMPLE).toString();

    assertFalse(proposal.contains(ContractFiles.SECRET), proposal);
    assertFalse(proposal.contains("7391"), proposal);
  }

  @ParameterizedTest
  @ValueSource(strings = {"[{\"a\": 1}]", "\"texto\"", "{}", " "})
  void refusesTheExampleThatIsNotAnObjectWithFields(String content) {
    assertEquals(InvalidContract.Code.FORMAT_UNKNOWN,
        assertThrows(InvalidContract.class, () -> read(content)).code());
  }

  @Test
  void refusesTheExampleThatIsNotJson() {
    assertEquals(InvalidContract.Code.NOT_READABLE,
        assertThrows(InvalidContract.class, () -> read("{a: 1")).code());
  }
}
