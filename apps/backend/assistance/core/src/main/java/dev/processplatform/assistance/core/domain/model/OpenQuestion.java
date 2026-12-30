package dev.processplatform.assistance.core.domain.model;

import java.util.List;

/**
 * O que falta saber para propor. {@code options} traz as respostas possíveis,
 * quando a escolha é fechada, e {@code nodeId}, o bloco a que ela se refere,
 * ou vazio quando é sobre o desenho inteiro.
 */
public record OpenQuestion(String question, List<String> options,
    String nodeId) {

  public OpenQuestion {
    options = List.copyOf(options);
  }
}
