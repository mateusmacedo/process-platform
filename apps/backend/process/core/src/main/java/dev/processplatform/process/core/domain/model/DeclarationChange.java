package dev.processplatform.process.core.domain.model;

/**
 * Uma definição do processo que mudou entre as revisões: {@code name} é o nome
 * dela ou, na que não tem um, o id; {@code kindLabel}, o que ela é, em PT-BR.
 */
public record DeclarationChange(String declarationId, String name,
    String kindLabel, RevisionChange change) {
}
