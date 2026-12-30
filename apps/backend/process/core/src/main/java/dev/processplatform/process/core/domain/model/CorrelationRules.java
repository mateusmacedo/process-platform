package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;
import dev.processplatform.process.graph.domain.model.RunKeyType;
import dev.processplatform.process.graph.domain.model.StructurePath;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;

/**
 * As propriedades e as chaves de correlação do processo (ADR 0057): referências
 * que existem, tipo conferível, expressão de extração bem escrita sobre um
 * campo da mensagem e, nas mensagens que o processo troca, chaves completas. As
 * assinaturas das chaves ficam em {@link CorrelationSubscriptionRules}.
 *
 * <p>
 * WHY: a chave pela metade é erro, e não aviso: na execução, a mensagem não a
 * levaria, e a espera casaria só pelo nome, sem ninguém saber.
 */
final class CorrelationRules {

  private static final String MESSAGE = ExpressionEngine.MESSAGE_ROOT;
  private static final String READING = MESSAGE + ".<campo>";
  private static final String PROPERTY = "A propriedade de correlação ";
  private static final String KEY = "A chave de correlação ";
  /** Liga os ids que dizem onde, na definição, está o problema. */
  static final String SEPARATOR = ".";

  private final ExpressionEngine expressions;
  private final CorrelationSubscriptionRules subscriptions;

  /** Sem catálogo de atividades. */
  CorrelationRules(ExpressionEngine expressions) {
    this(expressions, ActivityTypes.none());
  }

  CorrelationRules(ExpressionEngine expressions, ActivityTypes activities) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.subscriptions = new CorrelationSubscriptionRules(expressions,
        activities);
  }

  /** {@code graph} é o desenho principal, com as definições. */
  List<ValidationIssue> of(Graph graph) {
    Declarations declarations = graph.declarations();
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (CorrelationProperty property : declarations
        .correlationProperties()) {
      if (repeats(names, property.name())) {
        issues.add(ValidationIssue.ofDeclaration(
            "repeated-correlation-property-name", property.id(),
            "Mais de uma propriedade de correlação se chama "
                + quoted(property.displayName()) + "."));
      }
      typeIssue(declarations, property).ifPresent(issues::add);
      issues.addAll(expressionIssues(declarations, property));
    }
    issues.addAll(keyIssues(declarations));
    issues.addAll(subscriptions.of(graph));
    issues.addAll(usageIssues(graph));
    return issues;
  }

  private static boolean repeats(Set<String> seen, String name) {
    return name != null && !Names.isBlank(name)
        && !seen.add(Names.trim(name));
  }

  private static Optional<ValidationIssue> typeIssue(
      Declarations declarations, CorrelationProperty property) {
    String type = writtenType(property);
    if (type.isEmpty() || RunKeyType.simpleOf(type).isPresent()) {
      return Optional.empty();
    }
    Optional<ItemDeclaration> item = declarations.item(type);
    if (item.isEmpty()) {
      return Optional.of(ValidationIssue.ofDeclaration(
          "unknown-correlation-type", property.id(),
          PROPERTY + quoted(property.displayName())
              + " precisa ser texto, número, data, verdadeiro/falso ou uma "
              + "estrutura de dados do processo."));
    }
    return item.get().collection()
        ? Optional.of(ValidationIssue.ofDeclaration(
            "collection-correlation-type", property.id(),
            PROPERTY + quoted(property.displayName())
                + " precisa de uma estrutura que não seja uma coleção."))
        : nestedType(property, item.get());
  }

  /** WHY: a chave só compara valores simples; o resto sumiria dela. */
  private static Optional<ValidationIssue> nestedType(
      CorrelationProperty property, ItemDeclaration item) {
    List<String> nested = item.fields().stream()
        .filter(field -> !(field instanceof ActivityField))
        .map(field -> quoted(field.name())).toList();
    return nested.isEmpty()
        ? Optional.empty()
        : Optional.of(ValidationIssue.ofDeclaration("nested-correlation-type",
            property.id(), PROPERTY + quoted(property.displayName())
                + " precisa de uma estrutura só com campos simples; não cabem"
                + " na chave: " + String.join(", ", nested) + "."));
  }

  private static String writtenType(CorrelationProperty property) {
    return property.type() == null ? "" : Names.trim(property.type());
  }

  private List<ValidationIssue> expressionIssues(Declarations declarations,
      CorrelationProperty property) {
    if (property.retrievalExpressions().isEmpty()) {
      return List.of(ValidationIssue.ofDeclaration(
          "missing-retrieval-expression", property.id(),
          PROPERTY + quoted(property.displayName())
              + " precisa de uma expressão que tire o valor de uma "
              + "mensagem."));
    }
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (RetrievalExpression expression : property.retrievalExpressions()) {
      String itemId = property.id() + SEPARATOR + expression.messageRef();
      Optional<MessageDeclaration> message = declarations
          .message(expression.messageRef());
      if (!seen.add(expression.messageRef())) {
        issues.add(ValidationIssue.ofDeclaration(
            "repeated-retrieval-expression", itemId,
            PROPERTY + quoted(property.displayName())
                + " tem mais de uma expressão para a mesma mensagem."));
      } else if (message.isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration("unknown-message", itemId,
            PROPERTY + quoted(property.displayName())
                + " refere uma mensagem que não existe."));
      } else {
        pathIssue(declarations, property, expression, message.get(), itemId)
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  /** O primeiro problema da expressão que tira o valor da mensagem. */
  private Optional<ValidationIssue> pathIssue(Declarations declarations,
      CorrelationProperty property, RetrievalExpression expression,
      MessageDeclaration message, String itemId) {
    String where = "A expressão que tira " + quoted(property.displayName())
        + " da mensagem " + quoted(message.name());
    if (!expression.isCel()) {
      return Optional.of(ValidationIssue.ofDeclaration(
          "retrieval-expression-language", itemId,
          where + " está numa linguagem que a plataforma não calcula; use "
              + "CEL."));
    }
    String path = Names.trim(expression.messagePath());
    if (path.isEmpty()) {
      return Optional.of(ValidationIssue.ofDeclaration(
          "retrieval-expression-blank", itemId, where + " está vazia."));
    }
    List<ItemField> fields = declarations.structureOf(message)
        .map(ItemDeclaration::fields).orElse(List.of());
    boolean structured = isStructured(property);
    Check check = expressions.checkMessagePath(path);
    Optional<ExpressionFinding> finding = ExpressionFinding.of(check,
        read -> referenceFinding(read, fields, structured));
    if (finding.isPresent()) {
      return Optional.of(ValidationIssue.ofDeclaration("retrieval-expression",
          itemId, where + ": " + finding.get().text() + "."));
    }
    return onlyFieldOf(check, path, fields)
        .filter(field -> !(structured
            ? field instanceof ObjectField
            : serves(writtenType(property), field)))
        .map(field -> ValidationIssue.ofDeclaration(
            "correlation-type-mismatch", itemId,
            where + " lê o campo " + quoted(field.name())
                + ", que não é do tipo da propriedade."));
  }

  /** O tipo da propriedade é uma estrutura, e não um valor simples. */
  static boolean isStructured(CorrelationProperty property) {
    String type = writtenType(property);
    return !type.isEmpty() && RunKeyType.simpleOf(type).isEmpty();
  }

  /** A mensagem inteira só serve à propriedade que é uma estrutura. */
  private static Optional<ExpressionFinding> referenceFinding(
      List<String> path, List<ItemField> fields, boolean structured) {
    String root = path.getFirst();
    if (!MESSAGE.equals(root)) {
      return ExpressionFinding.error(quoted(root) + " não pode ser lido "
          + "aqui; leia um campo da mensagem como " + READING);
    }
    if (path.size() < 2) {
      return structured
          ? Optional.empty()
          : ExpressionFinding
              .error("leia um campo da mensagem como " + READING);
    }
    StructurePath reading = StructurePath.of(fields, withoutRoot(path));
    return reading.field().isPresent()
        ? Optional.empty()
        : ExpressionFinding
            .error("a mensagem não tem o campo " + quoted(reading.read()));
  }

  /** O campo, quando a expressão é só a leitura dele. */
  private static Optional<ItemField> onlyFieldOf(Check check, String path,
      List<ItemField> fields) {
    if (!(check instanceof Checked checked) || checked.references().size() != 1
        || !path.equals(
            String.join(SEPARATOR, checked.references().getFirst()))) {
      return Optional.empty();
    }
    List<String> read = checked.references().getFirst();
    return StructurePath.of(fields, withoutRoot(read)).field();
  }

  private static List<String> withoutRoot(List<String> path) {
    return path.subList(1, path.size());
  }

  /** O valor do campo entra na chave: só o simples, do tipo escrito. */
  private static boolean serves(String type, ItemField read) {
    return read instanceof ActivityField field && servesSimple(type, field);
  }

  /** O valor do campo pode ser do tipo simples da propriedade. */
  private static boolean servesSimple(String type, ActivityField field) {
    boolean text = switch (field.type()) {
      case TEXT, DATE, CHOICE -> true;
      case NUMBER, BOOLEAN -> false;
    };
    return RunKeyType.simpleOf(type).map(simple -> switch (simple) {
      case TEXT, CHOICE -> text;
      case DATE -> field.type() == ActivityField.Type.DATE
          || field.type() == ActivityField.Type.TEXT;
      case NUMBER, BOOLEAN -> field.type() == simple;
    }).orElse(true);
  }

  private static List<ValidationIssue> keyIssues(Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (CorrelationKey key : declarations.correlationKeys()) {
      if (repeats(names, key.name())) {
        issues.add(ValidationIssue.ofDeclaration(
            "repeated-correlation-key-name", key.id(),
            "Mais de uma chave de correlação se chama "
                + quoted(key.displayName()) + "."));
      }
      Set<String> seen = new HashSet<>();
      for (String ref : key.correlationPropertyRefs()) {
        String itemId = key.id() + SEPARATOR + ref;
        if (!seen.add(ref)) {
          issues.add(ValidationIssue.ofDeclaration(
              "repeated-correlation-property", itemId,
              KEY + quoted(key.displayName())
                  + " tem a mesma propriedade mais de uma vez."));
        } else if (declarations.correlationProperty(ref).isEmpty()) {
          issues.add(ValidationIssue.ofDeclaration(
              "unknown-correlation-property", itemId,
              KEY + quoted(key.displayName())
                  + " refere uma propriedade que não existe."));
        }
      }
    }
    return issues;
  }

  /**
   * O que as mensagens que o processo envia ou espera, e as assinaturas, pedem
   * das chaves.
   */
  private static List<ValidationIssue> usageIssues(Graph graph) {
    Declarations declarations = graph.declarations();
    List<MessageDeclaration> used = usedMessages(graph);
    List<ValidationIssue> issues = new ArrayList<>(
        emptyKeyIssues(declarations, !used.isEmpty()));
    for (MessageDeclaration message : used) {
      issues.addAll(coverageIssues(declarations, message));
    }
    return issues;
  }

  /** A chave sem propriedade só passa enquanto ninguém a usa. */
  private static List<ValidationIssue> emptyKeyIssues(
      Declarations declarations, boolean exchangesMessages) {
    Set<String> subscribed = new HashSet<>();
    for (CorrelationSubscription subscription : declarations
        .correlationSubscriptions()) {
      subscribed.add(subscription.correlationKeyRef());
    }
    String use = exchangesMessages
        ? " vale para as mensagens do processo"
        : " é usada por uma assinatura";
    List<ValidationIssue> issues = new ArrayList<>();
    for (CorrelationKey key : declarations.correlationKeys()) {
      boolean used = exchangesMessages || subscribed.contains(key.id());
      if (used && key.correlationPropertyRefs().isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration(
            "correlation-key-without-property", key.id(),
            KEY + quoted(key.displayName()) + use
                + " e precisa de ao menos uma propriedade."));
      }
    }
    return issues;
  }

  /**
   * A mensagem leva uma chave inteira ou não a leva: com a expressão de só
   * parte das propriedades, faltam as outras. A que não leva chave nenhuma num
   * processo que tem chaves casa só pelo nome, e isso é um aviso.
   */
  private static List<ValidationIssue> coverageIssues(
      Declarations declarations, MessageDeclaration message) {
    List<ValidationIssue> issues = new ArrayList<>();
    boolean carriesNone = true;
    boolean anyKey = false;
    for (CorrelationKey key : declarations.correlationKeys()) {
      List<CorrelationProperty> missing = new ArrayList<>();
      Set<String> refs = new LinkedHashSet<>(key.correlationPropertyRefs());
      for (String ref : refs) {
        declarations.correlationProperty(ref).filter(
            property -> property.expressionFor(message.id()).isEmpty())
            .ifPresent(missing::add);
      }
      anyKey = anyKey || !refs.isEmpty();
      if (missing.size() < refs.size()) {
        carriesNone = false;
        missing.forEach(property -> issues
            .add(missingInMessage(key, property, message)));
      }
    }
    if (anyKey && carriesNone) {
      issues.add(ValidationIssue.ofDeclaration(
          "message-without-correlation-key", message.id(),
          "A mensagem " + quoted(message.name())
              + " não leva nenhuma chave de correlação do processo; ela só é "
              + "entregue quando uma única execução a espera.")
          .warning());
    }
    return issues;
  }

  private static ValidationIssue missingInMessage(CorrelationKey key,
      CorrelationProperty property, MessageDeclaration message) {
    return ValidationIssue.ofDeclaration("incomplete-correlation-key",
        String.join(SEPARATOR, key.id(), property.id(), message.id()),
        KEY + quoted(key.displayName()) + " está incompleta na mensagem "
            + quoted(message.name()) + ": falta a expressão da propriedade "
            + quoted(property.displayName()) + ".");
  }

  /** As mensagens declaradas que algum bloco, em qualquer nível, refere. */
  private static List<MessageDeclaration> usedMessages(Graph graph) {
    Set<String> refs = new LinkedHashSet<>();
    collectRefs(graph, graph.declarations(), refs);
    return graph.declarations().messages().stream()
        .filter(message -> refs.contains(message.id())).toList();
  }

  private static void collectRefs(Graph level, Declarations declarations,
      Set<String> refs) {
    for (Node node : level.nodes()) {
      MessageTasks.messageRefOf(node).ifPresent(refs::add);
      MessageTasks.sentBy(node, declarations).map(MessageDeclaration::id)
          .ifPresent(refs::add);
      for (EventDefinition definition : EventDefinitions.of(node,
          declarations)) {
        declarations.messageOf(definition).map(MessageDeclaration::id)
            .ifPresent(refs::add);
      }
      Graph inner = node.data().process();
      if (inner != null) {
        collectRefs(inner, declarations, refs);
      }
    }
  }

  static String quoted(String name) {
    return "\"" + name + "\"";
  }
}
