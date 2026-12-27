package dev.processplatform.process.adapters.out.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.application.service.NoExpressions;
import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;

/** Lê um arquivo e confere a proposta contra as regras do núcleo. */
final class Proposals {

  private static final DetectedContracts CONTRACTS = new DetectedContracts();

  private Proposals() {
  }

  static ContractIndex list(ContractFile file) {
    return CONTRACTS.list(file);
  }

  static ContractProposal propose(ContractFile file, String... sourceKeys) {
    return CONTRACTS.propose(file, Set.of(sourceKeys));
  }

  /** A proposta com todas as operações que podem ser importadas. */
  static ContractProposal proposeAll(ContractFile file) {
    return CONTRACTS.propose(file,
        list(file).operations().stream()
            .filter(operation -> operation.refusal() == null)
            .map(ContractOperation::sourceKey).collect(Collectors.toSet()));
  }

  static ContractOperation only(ContractFile file) {
    List<ContractOperation> operations = list(file).operations();
    assertEquals(1, operations.size(), operations::toString);
    return operations.getFirst();
  }

  static InvalidContract refusalOf(ContractFile file) {
    return assertThrows(InvalidContract.class, () -> CONTRACTS.list(file));
  }

  /** O vínculo HTTP da primeira operação proposta. */
  static HttpBinding bindingOf(ContractProposal proposal) {
    return (HttpBinding) proposal.declarations().serviceContracts().getFirst()
        .bindings().getFirst().transport();
  }

  /** Cada campo de entrada como {@code campo lugar nome}. */
  static List<String> placesOf(ContractProposal proposal) {
    return bindingOf(proposal).input().stream()
        .map(input -> input.field() + " " + input.place().value() + " "
            + input.name())
        .toList();
  }

  static List<String> codesOf(List<ContractNotice> notices) {
    return notices.stream().map(ContractNotice::code).toList();
  }

  /** Os nomes dos campos obrigatórios de uma estrutura da proposta. */
  static List<String> requiredIn(ContractProposal proposal, String item) {
    return fieldsOf(proposal, item).stream().filter(ItemField::required)
        .map(ItemField::name).toList();
  }

  static List<ItemField> fieldsOf(ContractProposal proposal, String item) {
    ItemDeclaration declared = proposal.declarations().itemDefinitions()
        .stream().filter(candidate -> candidate.id().equals(item)).findFirst()
        .orElseThrow();
    return List.copyOf(declared.structure().fields());
  }

  /** A proposta passa na validação e volta igual do documento. */
  static void assertAccepted(ContractProposal proposal) {
    Declarations declarations = proposal.declarations();
    Graph graph = new Graph(List.of(), List.of(), List.of(), declarations);
    GraphValidator validator = new GraphValidator(new NoExpressions());
    List<ValidationIssue> ofEmpty = validator
        .validate(new Graph(List.of(), List.of(), List.of()));
    List<ValidationIssue> errors = validator.validate(graph).stream()
        .filter(ValidationIssue::isError)
        .filter(issue -> !ofEmpty.contains(issue)).toList();
    JsonNode document = GraphDocument.newDocument(graph);

    assertEquals(List.of(), errors);
    assertEquals(declarations,
        GraphDocument.read(document).graph().declarations());
  }
}
