package dev.processplatform.run.core.domain.model;

/**
 * Um evento de borda da atividade: o id e o nome dele no desenho e o gatilho
 * ({@code timer}, {@code message}, {@code signal}, {@code escalation},
 * {@code error} ou {@code person}, a exceção que uma pessoa registrou).
 */
public record BoundaryRef(String id, String name, String trigger) {

  public BoundaryRef {
    Texts.require(id, "a borda");
    Texts.require(name, "o nome da borda");
    Texts.require(trigger, "o gatilho da borda");
  }
}
