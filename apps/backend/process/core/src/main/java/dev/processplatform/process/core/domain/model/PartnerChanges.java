package dev.processplatform.process.core.domain.model;

/**
 * O que muda num parceiro. Campo nulo fica como está; a descrição vazia e as
 * extensões sem nenhum valor tiram as gravadas.
 */
public record PartnerChanges(String name, String description,
    PartnerExtensions extensions) {
}
