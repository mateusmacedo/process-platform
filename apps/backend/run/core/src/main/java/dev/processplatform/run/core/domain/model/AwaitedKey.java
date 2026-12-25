package dev.processplatform.run.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;

/**
 * O que uma espera exige de uma chave de correlação da mensagem, com o dono do
 * valor que a execução já tem para ela; {@code owner} falta ({@code null}) na
 * chave que ninguém preencheu, que aceita qualquer valor.
 */
public record AwaitedKey(RunKeyCriterion criterion, RunKeyOwner owner) {

  public AwaitedKey {
    Objects.requireNonNull(criterion, "criterion");
  }
}
