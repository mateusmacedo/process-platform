package dev.processplatform.assistance.core.domain.model;

/** Quantos erros e avisos a validação do desenho aplicado acusou. */
public record ValidationTally(int errors, int warnings) {
}
