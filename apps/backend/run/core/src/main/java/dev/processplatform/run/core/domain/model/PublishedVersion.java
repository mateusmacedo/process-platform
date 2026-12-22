package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * A versão publicada que o {@code process} confirma, o nome do processo e se
 * ela ainda aceita inícios: a desativada continua legível, mas não começa
 * execução nova (ADR 0039).
 */
public record PublishedVersion(ProcessRef version, String processName,
    boolean active) {

  public PublishedVersion {
    Objects.requireNonNull(version, "version");
    Texts.require(processName, "o nome do processo");
  }
}
