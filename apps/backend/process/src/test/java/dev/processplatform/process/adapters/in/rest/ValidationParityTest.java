package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.ValidationIssue;

/**
 * Tabela de equivalência da validação: cada fixture de
 * {@code validation-parity/} traz um grafo no formato do documento do painel e
 * as issues que a validação do painel deu para ele; o núcleo, com o CEL de
 * verdade, precisa dar as mesmas.
 *
 * <p>
 * NOTE: as fixtures saem de um spec temporário do painel, rodado uma vez e
 * descartado; as regras só do Java (salto entre ramos, chamada a
 * subprocesso, ciclo sem Laço, data do temporizador sem o fuso e política de
 * vencimento e compensação, ADR 0043)
 * não têm par no painel e ficam fora da comparação. O demo 4 troca a
 * Convergência do retrabalho por um Laço, com o
 * limite atingido levado a um Fim próprio (ADR 0041), à mão. A saída
 * "Prazo expirado" da tarefa humana e da aprovação com prazo (versão 2 do
 * catálogo) entrou à mão nas issues esperadas ({@code port-unlinked} e o
 * {@code inner-issues} do subprocesso que a contém): o painel deixou de
 * validar com o ADR 0028 e mostra as issues do {@code process}, então não
 * há outro lado a gerar de novo. Pelo mesmo caminho, os avisos do
 * destinatário e do canal do envio de mensagem saíram à mão: o editor deixou
 * de oferecer os dois, porque quem envia é a atividade. Pelo mesmo motivo, a
 * borda aceita em toda atividade (versão 10 do catálogo) entrou à mão, e as
 * regras que nasceram com ela ({@code boundary-without-definition} e
 * {@code boundary-path-rejoins}) ficam só no Java; também à mão, a espera sem
 * evento passou de aviso a erro ({@code missing-event-definition}, versão 12),
 * mais de um Início e mais de uma saída do Início deixaram de ser erro, e a
 * leitura de uma entrada fora do subprocesso passou de erro a aviso (versão
 * 13).
 */
class ValidationParityTest {

  private static final String FIXTURES = "/validation-parity";
  private static final Set<String> JAVA_ONLY = Set.of("parallel-jump",
      "call-unreadable", "call-too-deep", "undeclared-loop",
      "until-without-offset", "invalid-on-expiry", "invalid-expiry-assignee",
      "missing-expiry-assignee", "invalid-cancel-propagation",
      "compensation-too-long", "invalid-compensation-assignee",
      "boundary-without-definition", "boundary-path-rejoins");
  private static final ObjectMapper JSON = new ObjectMapper();

  private static final Pattern WRITING_POSITION = Pattern
      .compile("perto da posição \\d+");

  private final GraphValidator validator = new GraphValidator(
      new CelExpressionEngine());

  /** O que se compara de cada issue, nos dois lados. */
  record Comparable(String key, String severity, String message,
      String nodeId, String edgeId, String branchId) {
  }

  static Stream<String> fixtures() throws IOException, URISyntaxException {
    URL folder = ValidationParityTest.class.getResource(FIXTURES);
    try (Stream<Path> files = Files.list(Path.of(folder.toURI()))) {
      return files.map(path -> path.getFileName().toString()).sorted()
          .toList().stream();
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("fixtures")
  void givesTheSameIssuesAsThePanel(String fixture) throws IOException {
    JsonNode content = read(fixture);

    List<ValidationIssue> found = validator
        .validate(ProcessDocuments.graphOf(content.get("document")));

    assertEquals(expected(content.get("issues")), comparable(found));
  }

  @Test
  void coversTheSamplesAndEveryRuleOfThePanel() throws Exception {
    List<String> names = fixtures().toList();

    assertTrue(names.size() >= 20, () -> "fixtures: " + names);
    assertTrue(names.contains("sample-process.json"));
  }

  @Test
  void flagsTheJumpBetweenParallelBranchesThatThePanelMisses()
      throws IOException {
    JsonNode content = read("rule-parallel-jump-java-only.json");

    List<ValidationIssue> found = validator
        .validate(ProcessDocuments.graphOf(content.get("document")));

    assertEquals(0, content.get("issues").size());
    assertEquals(List.of("parallel-jump:a1-y-m", "parallel-jump:b1-out-m"),
        found.stream().map(ValidationIssue::key).toList());
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"rule-flow-unreachable-and-cycle.json",
      "rule-pairs-and-branch-walks.json", "rule-invalid-edges.json",
      "demo-4-v1.json"})
  void acceptsTheCyclesThatWaitForAPerson(String fixture)
      throws IOException {
    JsonNode content = read(fixture);

    List<String> found = validator
        .validate(ProcessDocuments.graphOf(content.get("document"))).stream()
        .filter(issue -> issue.code().equals("undeclared-loop"))
        .map(ValidationIssue::key).toList();

    assertEquals(List.of(), found);
  }

  @Test
  void warnsAboutTheTimerDateWithoutTheOffsetThatThePanelDoesNotKnow()
      throws IOException {
    JsonNode content = read("rule-field-formats-and-modes.json");

    List<ValidationIssue> found = validator
        .validate(ProcessDocuments.graphOf(content.get("document"))).stream()
        .filter(issue -> issue.code().equals("until-without-offset"))
        .toList();

    assertEquals(List.of("until-without-offset:tm4"),
        found.stream().map(ValidationIssue::key).toList());
    assertEquals("warning", found.get(0).severity().value());
  }

  @Test
  void asksForTheEventOfTheBoundariesWithoutTheOldTrigger()
      throws IOException {
    JsonNode content = read("rule-node-ports-and-operation.json");

    List<String> found = validator
        .validate(ProcessDocuments.graphOf(content.get("document"))).stream()
        .filter(issue -> issue.code().equals("boundary-without-definition"))
        .map(ValidationIssue::key).toList();

    assertEquals(List.of("boundary-without-definition:x1",
        "boundary-without-definition:x2"), found);
  }

  private static JsonNode read(String fixture) throws IOException {
    try (var stream = ValidationParityTest.class
        .getResourceAsStream(FIXTURES + "/" + fixture)) {
      return JSON.readTree(stream);
    }
  }

  private static List<Comparable> expected(JsonNode issues) {
    List<Comparable> expected = new ArrayList<>();
    for (JsonNode issue : issues) {
      expected.add(new Comparable(issue.get("key").textValue(),
          issue.get("severity").textValue(),
          withoutWritingPosition(issue.get("message").textValue()),
          textOrNull(issue.get("nodeId")), textOrNull(issue.get("edgeId")),
          textOrNull(issue.get("branchId"))));
    }
    return expected;
  }

  /**
   * O painel só traz o ramo ({@code branchId}) nas issues de ramo; no núcleo
   * o item é mais geral, e conta como ramo quando o campo é o dos ramos.
   */
  private static List<Comparable> comparable(List<ValidationIssue> issues) {
    List<Comparable> comparable = new ArrayList<>();
    for (ValidationIssue issue : issues) {
      if (JAVA_ONLY.contains(issue.code())) {
        continue;
      }
      String branchId = "branches".equals(issue.field())
          ? issue.itemId()
          : null;
      comparable.add(new Comparable(issue.key(), issue.severity().value(),
          withoutWritingPosition(issue.message()), issue.nodeId(),
          issue.edgeId(), branchId));
    }
    return comparable;
  }

  /**
   * WHY: a posição do erro de escrita é uma divergência conhecida entre o
   * {@code @bufbuild/cel} e o {@code dev.cel} (ADR 0019): cada biblioteca
   * aponta um símbolo diferente. O resto da mensagem continua comparado.
   */
  private static String withoutWritingPosition(String message) {
    return WRITING_POSITION.matcher(message).replaceAll("perto da posição N");
  }

  private static String textOrNull(JsonNode node) {
    return node == null ? null : node.textValue();
  }
}
