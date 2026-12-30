package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CorrelationRules.SEPARATOR;
import static dev.processplatform.process.core.domain.model.CorrelationRules.isStructured;
import static dev.processplatform.process.core.domain.model.CorrelationRules.quoted;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.CorrelationPropertyBinding;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * As assinaturas que ligam as chaves de correlação aos dados do processo (ADR
 * 0057): uma por chave, com um vínculo para cada propriedade dela e uma
 * expressão bem escrita sobre os dados das etapas do processo principal.
 *
 * <p>
 * WHY: a assinatura pela metade é erro, e não aviso: a chave não seria
 * calculada, e a espera ficaria livre para a mensagem de outra execução.
 */
final class CorrelationSubscriptionRules {

  /** {@code etapas} e o bloco: a leitura de todos os dados dele. */
  private static final int WHOLE_STEP = 2;

  private final ExpressionEngine expressions;
  private final ActivityTypes activities;

  CorrelationSubscriptionRules(ExpressionEngine expressions,
      ActivityTypes activities) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.activities = Objects.requireNonNull(activities, "activities");
  }

  /** {@code graph} é o desenho principal, com as definições. */
  List<ValidationIssue> of(Graph graph) {
    Declarations declarations = graph.declarations();
    if (declarations.correlationSubscriptions().isEmpty()) {
      return List.of();
    }
    DataContext context = new DataContext(
        OfferedStep.of(graph, Semantics.CURRENT, activities), null, null)
        .withChoices(ChoiceOptions.ofSteps(expressions, graph, activities));
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> subscribed = new HashSet<>();
    for (CorrelationSubscription subscription : declarations
        .correlationSubscriptions()) {
      Optional<CorrelationKey> key = declarations
          .correlationKey(subscription.correlationKeyRef());
      if (key.isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration("unknown-correlation-key",
            subscription.id(),
            "Uma assinatura de correlação refere uma chave que não existe."));
      } else if (!subscribed.add(key.get().id())) {
        issues.add(ValidationIssue.ofDeclaration(
            "repeated-correlation-subscription", subscription.id(),
            "A chave de correlação " + quoted(key.get().displayName())
                + " tem mais de uma assinatura."));
      } else {
        issues.addAll(
            bindingIssues(declarations, key.get(), subscription, context));
        issues.addAll(missingIssues(declarations, key.get(), subscription));
      }
    }
    return issues;
  }

  private List<ValidationIssue> bindingIssues(Declarations declarations,
      CorrelationKey key, CorrelationSubscription subscription,
      DataContext context) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (CorrelationPropertyBinding binding : subscription.bindings()) {
      String ref = binding.correlationPropertyRef();
      String itemId = subscription.id() + SEPARATOR + ref;
      Optional<CorrelationProperty> property = declarations
          .correlationProperty(ref);
      if (property.isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration(
            "unknown-correlation-property", itemId,
            subject(key) + " refere uma propriedade que não existe."));
      } else if (!seen.add(ref)) {
        issues.add(ValidationIssue.ofDeclaration(
            "repeated-correlation-binding", itemId,
            subject(key) + " tem mais de um vínculo para a propriedade "
                + quoted(property.get().displayName()) + "."));
      } else if (!key.correlationPropertyRefs().contains(ref)) {
        issues.add(ValidationIssue.ofDeclaration(
            "correlation-binding-outside-key", itemId,
            subject(key) + " tem um vínculo para "
                + quoted(property.get().displayName())
                + ", que não é uma propriedade dela."));
      } else {
        pathIssue(key, property.get(), binding, context, itemId)
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  private static String subject(CorrelationKey key) {
    return "A assinatura da chave de correlação "
        + quoted(key.displayName());
  }

  /** O primeiro problema da expressão sobre os dados do processo. */
  private Optional<ValidationIssue> pathIssue(CorrelationKey key,
      CorrelationProperty property, CorrelationPropertyBinding binding,
      DataContext context, String itemId) {
    String where = "O vínculo da propriedade "
        + quoted(property.displayName()) + " na assinatura da chave "
        + quoted(key.displayName());
    if (!binding.isCel()) {
      return Optional.of(ValidationIssue.ofDeclaration(
          "correlation-binding-language", itemId,
          where + " está numa linguagem que a plataforma não calcula; use "
              + "CEL."));
    }
    String path = Names.trim(binding.dataPath());
    if (path.isEmpty()) {
      return Optional.of(ValidationIssue.ofDeclaration(
          "correlation-binding-blank", itemId,
          where + " está sem expressão."));
    }
    boolean structured = isStructured(property);
    return ExpressionFinding
        .of(expressions.check(path),
            read -> structured && readsWholeStep(read, context)
                ? Optional.empty()
                : ExpressionFinding.ofReference(read, context),
            context.choices())
        .map(finding -> ValidationIssue.ofDeclaration(
            finding.codeOr("correlation-binding-expression"), itemId,
            where + ": " + finding.text() + ".")
            .withSeverity(finding.severity()));
  }

  /** Os dados inteiros de um bloco só servem à propriedade com estrutura. */
  private static boolean readsWholeStep(List<String> path,
      DataContext context) {
    return path.size() == WHOLE_STEP
        && ExpressionEngine.STEPS_ROOT.equals(path.getFirst())
        && context.step(path.getLast()).isPresent();
  }

  /** A propriedade que não existe já é um problema da própria chave. */
  private static List<ValidationIssue> missingIssues(
      Declarations declarations, CorrelationKey key,
      CorrelationSubscription subscription) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (String ref : new LinkedHashSet<>(key.correlationPropertyRefs())) {
      declarations.correlationProperty(ref)
          .filter(property -> subscription.bindingFor(ref).isEmpty())
          .ifPresent(property -> issues.add(ValidationIssue.ofDeclaration(
              "missing-correlation-binding",
              subscription.id() + SEPARATOR + ref,
              subject(key) + " precisa de um vínculo para a propriedade "
                  + quoted(property.displayName()) + ".")));
    }
    return issues;
  }
}
