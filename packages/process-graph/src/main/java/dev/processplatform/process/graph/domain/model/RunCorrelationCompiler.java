package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * O que cada mensagem declarada leva além da carga, o prazo dela e as chaves de
 * correlação, e as chaves que o processo calcula pelos dados dele, na parte do
 * {@link RunCompiler} que trata delas.
 *
 * <p>
 * NOTE: a mensagem leva a chave quando todas as propriedades dela têm uma
 * expressão para essa mensagem. O que a validação aponta fica de fora: a chave
 * sem propriedade, a que falta para uma mensagem, a assinatura sem o vínculo de
 * uma propriedade e a expressão em branco ou em outra linguagem.
 */
final class RunCorrelationCompiler {

  private RunCorrelationCompiler() {
  }

  static List<RunMessageTerms> termsOf(Declarations declarations,
      Semantics semantics) {
    List<RunMessageTerms> terms = new ArrayList<>();
    if (!semantics.correlatesMessages()) {
      return terms;
    }
    for (MessageDeclaration message : declarations.messages()) {
      String name = RunStep.filled(message.name());
      if (name != null) {
        terms.add(new RunMessageTerms(name,
            RunStep.filled(message.retention()),
            keysOf(message, declarations)));
      }
    }
    return terms;
  }

  private static List<RunCorrelationKey> keysOf(MessageDeclaration message,
      Declarations declarations) {
    List<RunCorrelationKey> keys = new ArrayList<>();
    for (CorrelationKey key : declarations.correlationKeys()) {
      List<RunCorrelationKey.Part> parts = new ArrayList<>();
      LinkedHashSet<String> refs = new LinkedHashSet<>(
          key.correlationPropertyRefs());
      for (String ref : refs) {
        partOf(ref, message, declarations).ifPresent(parts::add);
      }
      if (!refs.isEmpty() && parts.size() == refs.size()) {
        keys.add(new RunCorrelationKey(key.id(), key.displayName(), parts));
      }
    }
    return keys;
  }

  private static Optional<RunCorrelationKey.Part> partOf(String propertyId,
      MessageDeclaration message, Declarations declarations) {
    return declarations.correlationProperty(propertyId)
        .flatMap(property -> property.expressionFor(message.id())
            .filter(RetrievalExpression::isCel)
            .map(RetrievalExpression::messagePath).map(RunStep::filled)
            .map(path -> new RunCorrelationKey.Part(property.id(),
                property.displayName(),
                RunKeyType.of(property, declarations), path)));
  }

  /** As chaves com assinatura; da mesma chave, vale a primeira. */
  static List<RunKeySubscription> subscriptionsOf(Declarations declarations,
      Semantics semantics) {
    if (!semantics.correlatesMessages()) {
      return List.of();
    }
    Map<String, RunKeySubscription> byKey = new LinkedHashMap<>();
    for (CorrelationSubscription declared : declarations
        .correlationSubscriptions()) {
      declarations.correlationKey(declared.correlationKeyRef())
          .flatMap(key -> subscriptionOf(key, declared, declarations))
          .ifPresent(read -> byKey.putIfAbsent(read.key(), read));
    }
    return List.copyOf(byKey.values());
  }

  private static Optional<RunKeySubscription> subscriptionOf(
      CorrelationKey key, CorrelationSubscription declared,
      Declarations declarations) {
    Set<String> refs = new LinkedHashSet<>(key.correlationPropertyRefs());
    List<RunKeySubscription.Source> sources = new ArrayList<>();
    for (String ref : refs) {
      sourceOf(ref, declared, declarations).ifPresent(sources::add);
    }
    return refs.isEmpty() || sources.size() < refs.size()
        ? Optional.empty()
        : Optional.of(new RunKeySubscription(key.id(), key.displayName(),
            sources));
  }

  private static Optional<RunKeySubscription.Source> sourceOf(
      String propertyId, CorrelationSubscription declared,
      Declarations declarations) {
    return declarations.correlationProperty(propertyId)
        .flatMap(property -> declared.bindingFor(property.id())
            .filter(CorrelationPropertyBinding::isCel)
            .map(CorrelationPropertyBinding::dataPath).map(RunStep::filled)
            .map(path -> new RunKeySubscription.Source(property.id(),
                property.displayName(),
                RunKeyType.of(property, declarations), path)));
  }
}
