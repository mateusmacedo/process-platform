package dev.processplatform.process.core.domain.model;

/**
 * Uma definição do processo que mudou entre as revisões: {@code name} é o do
 * erro, ou o id nas demais; {@code kindLabel}, o que ela é, em PT-BR.
 */
public record DeclarationChange(String declarationId, String name,
    String kindLabel, RevisionChange change) {
}
