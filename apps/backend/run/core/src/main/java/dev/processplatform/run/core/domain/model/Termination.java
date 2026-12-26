package dev.processplatform.run.core.domain.model;

/**
 * O Fim de término que encerrou um nível: o endereço dele no desenho e o nome
 * na tela.
 */
public record Termination(String step, String name) {

  public Termination {
    Texts.require(step, "o Fim de término");
    Texts.require(name, "o nome do Fim de término");
  }
}
