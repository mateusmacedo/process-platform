package dev.processplatform.run.core.domain.model;

/**
 * O vínculo entre a coluna e o processo que o {@code board} fixou no cartão,
 * na versão em uso quando a execução foi reservada.
 */
public record BindingRef(String key, int version) {

  public BindingRef {
    Texts.require(key, "a chave do vínculo");
    Texts.requirePositive(version, "a versão do vínculo");
  }
}
