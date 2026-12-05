package dev.playground.board.core.domain.model;

/** Fatos do quadro (ADR 0037). */
public sealed interface BoardFact extends DomainFact {

  record BoardCreated(Occurrence occurrence, String name, String codePrefix)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.created.v1";
    }
  }

  record BoardRenamed(Occurrence occurrence, String name)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.renamed.v1";
    }
  }

  record CodePrefixChanged(Occurrence occurrence, String codePrefix)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.code-prefix-changed.v1";
    }
  }

  record DoneColumnChosen(Occurrence occurrence, String columnId)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.done-column-chosen.v1";
    }
  }

  record DoneColumnCleared(Occurrence occurrence) implements BoardFact {

    @Override
    public String type() {
      return "board.done-column-cleared.v1";
    }
  }

  record BoardRuleEnabled(Occurrence occurrence, String rule)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.rule-enabled.v1";
    }
  }

  record BoardRuleDisabled(Occurrence occurrence, String rule)
      implements
        BoardFact {

    @Override
    public String type() {
      return "board.rule-disabled.v1";
    }
  }

  record BoardDeleted(Occurrence occurrence) implements BoardFact {

    @Override
    public String type() {
      return "board.deleted.v1";
    }
  }
}
