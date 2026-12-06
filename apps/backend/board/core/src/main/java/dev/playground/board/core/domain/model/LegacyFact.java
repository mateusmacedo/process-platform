package dev.playground.board.core.domain.model;

/**
 * Fatos dos campos de transição (ADR 0028 e ADR 0037): vão só para a outbox,
 * sem histórico, porque os registros do processo ficam dentro do próprio
 * campo, e o painel os junta ao histórico do cartão.
 *
 * <p>
 * NOTE: o fato diz só qual campo mudou ({@code field}, o nome do contrato),
 * e não leva o valor, que o serviço não lê e pode ter centenas de KB.
 */
public sealed interface LegacyFact extends DomainFact {

  String field();

  record CardLegacyStored(Occurrence occurrence, String field)
      implements
        LegacyFact {

    @Override
    public String type() {
      return "card.legacy-stored.v1";
    }
  }

  record CardLegacyCleared(Occurrence occurrence, String field)
      implements
        LegacyFact {

    @Override
    public String type() {
      return "card.legacy-cleared.v1";
    }
  }

  record BoardLegacyStored(Occurrence occurrence, String field)
      implements
        LegacyFact {

    @Override
    public String type() {
      return "board.legacy-stored.v1";
    }
  }

  record BoardLegacyCleared(Occurrence occurrence, String field)
      implements
        LegacyFact {

    @Override
    public String type() {
      return "board.legacy-cleared.v1";
    }
  }
}
