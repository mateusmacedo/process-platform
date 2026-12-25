package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * O que cada mensagem declarada leva além da carga: o prazo dela e as chaves de
 * correlação, na parte do {@link RunCompiler} que trata delas.
 *
 * <p>
 * NOTE: a mensagem leva a chave quando todas as propriedades dela têm uma
 * expressão para essa mensagem. O que a validação aponta fica de fora: a chave
 * sem propriedade, a que falta para uma mensagem e a expressão em branco ou em
 * outra linguagem.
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
}
