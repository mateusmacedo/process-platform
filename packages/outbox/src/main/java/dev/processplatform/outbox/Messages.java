package dev.processplatform.outbox;

import java.util.Objects;
import java.util.Set;

/**
 * O que um serviço publica no barramento de domínio: o tipo com esquema em
 * {@code packages/contracts} (ADR 0031) e os comandos internos do próprio
 * serviço, que passam pelo barramento sem esquema (ADR 0040). Os outros fatos
 * ficam só na outbox, até o TTL (ADR 0037).
 */
public final class Messages {

  private final Set<String> commands;

  private Messages(Set<String> commands) {
    this.commands = Set.copyOf(commands);
  }

  /** Só os tipos com esquema no {@code contracts}. */
  public static Messages withSchemas() {
    return new Messages(Set.of());
  }

  /** Os tipos com esquema e os comandos internos do serviço. */
  public static Messages withSchemasAndCommands(Set<String> commands) {
    Objects.requireNonNull(commands, "commands");
    return new Messages(commands);
  }

  public boolean published(String type) {
    return commands.contains(type) || ContractSchemas.exists(type);
  }
}
