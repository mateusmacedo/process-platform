package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.ScriptBlocks;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O bloco de script: o formato que a plataforma executa, ao menos um resultado
 * declarado, nos tipos que um script devolve, e o script bem escrito, que lê
 * dados que existem e devolve os resultados declarados.
 *
 * <p>
 * NOTE: as chaves do mapa só são conferidas quando o script as escreve; as que
 * um cálculo monta só se conhecem na execução. As que faltam saem num problema
 * só, porque a chave do problema é a do bloco.
 */
final class ScriptRules {

  private final ExpressionEngine expressions;

  ScriptRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  List<ValidationIssue> of(Node node, DataContext context) {
    if (!ScriptBlocks.isScript(node)) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>(resultIssues(node));
    if (!ScriptBlocks.runsHere(node)) {
      issues.add(issue("unsupported-script-format", node,
          NodeField.SCRIPT_FORMAT, "o formato do script precisa ser "
              + ScriptBlocks.CEL_FORMAT
              + ", o único que a plataforma executa"));
      return issues;
    }
    String script = ScriptBlocks.scriptOf(node);
    if (script == null) {
      issues.add(issue("missing-script", node, NodeField.SCRIPT,
          "falta escrever o script"));
      return issues;
    }
    issues.addAll(writtenIssues(node, script, context));
    return issues;
  }

  private static List<ValidationIssue> resultIssues(Node node) {
    List<StepField> results = node.data().fields();
    if (results.isEmpty()) {
      return List.of(issue("script-without-results", node, NodeField.FIELDS,
          "falta declarar ao menos um resultado do script"));
    }
    List<ValidationIssue> issues = new ArrayList<>();
    int position = 0;
    for (StepField result : results) {
      position++;
      if (!ScriptBlocks.returns(result.type())) {
        issues.add(ValidationIssue
            .ofItemOfNode("script-result-type", result.id(), node.id(),
                node.name() + ": o resultado \"" + result.nameAt(position)
                    + "\" precisa ser texto, número, data, lista de opções"
                    + " ou caixa de seleção.")
            .about(NodeField.FIELDS));
      }
    }
    return issues;
  }

  private List<ValidationIssue> writtenIssues(Node node, String script,
      DataContext context) {
    Optional<ExpressionFinding> finding = ExpressionFinding.of(
        expressions.checkScript(script),
        path -> ExpressionFinding.ofReference(path, context),
        context.choices());
    List<ValidationIssue> issues = new ArrayList<>();
    finding.map(found -> found
        .issueOfNode("invalid-script", node.id(), NodeField.SCRIPT.jsonName(),
            node.name() + ": o script: " + found.text() + ".")
        .about(NodeField.SCRIPT)).ifPresent(issues::add);
    expressions.scriptKeysOf(script)
        .ifPresent(returned -> issues.addAll(keyIssues(node, returned)));
    return issues;
  }

  private static List<ValidationIssue> keyIssues(Node node,
      List<String> returned) {
    Collection<String> declared = OfferedStep.fieldKeys(node.data().fields())
        .values();
    Set<String> missing = without(declared, returned);
    Set<String> unknown = without(returned, declared);
    List<ValidationIssue> issues = new ArrayList<>();
    if (!missing.isEmpty()) {
      issues.add(issue("script-result-missing", node, NodeField.SCRIPT,
          "o script não devolve " + quoted(missing)
              + ", que o bloco declara nos resultados"));
    }
    if (!unknown.isEmpty()) {
      issues.add(issue("script-result-unknown", node, NodeField.SCRIPT,
          "o script devolve " + quoted(unknown)
              + ", que não está nos resultados declarados"));
    }
    return issues;
  }

  private static String quoted(Set<String> keys) {
    return keys.stream().map(key -> "\"" + Names.trim(key) + "\"")
        .collect(Collectors.joining(", "));
  }

  private static Set<String> without(Collection<String> keys,
      Collection<String> removed) {
    Set<String> left = new LinkedHashSet<>(keys);
    left.removeAll(Set.copyOf(removed));
    return left;
  }

  private static ValidationIssue issue(String code, Node node,
      NodeField field, String text) {
    return ValidationIssue.ofNode(code, node.id(),
        node.name() + ": " + text + ".").about(field);
  }
}
