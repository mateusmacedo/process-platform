package dev.processplatform.board.core.domain.model;

/**
 * Fatos da automação (ADR 0037 e ADR 0047). São internos ao {@code board}: a
 * execução das ações gera os próprios fatos dos cartões, e estes não têm
 * esquema em {@code packages/contracts}.
 */
public sealed interface AutomationFact extends DomainFact {

  record AutomationCreated(Occurrence occurrence, String boardId, String name,
      boolean enabled) implements AutomationFact {

    @Override
    public String type() {
      return "automation.created.v1";
    }
  }

  record AutomationChanged(Occurrence occurrence, String name,
      boolean enabled) implements AutomationFact {

    @Override
    public String type() {
      return "automation.changed.v1";
    }
  }

  record AutomationRemoved(Occurrence occurrence) implements AutomationFact {

    @Override
    public String type() {
      return "automation.removed.v1";
    }
  }
}
