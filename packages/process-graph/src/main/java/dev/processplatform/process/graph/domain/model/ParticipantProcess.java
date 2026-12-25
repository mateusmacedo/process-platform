package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O processo que o participante usa na colaboração, o {@code processRef} do
 * BPMN: o próprio processo do documento ou uma versão publicada de outro.
 *
 * <p>
 * NOTE: o participante sem processo é a caixa-preta, de quem só se conhecem as
 * mensagens.
 */
public sealed interface ParticipantProcess {

  /** O processo do documento em que a colaboração está. */
  record Self() implements ParticipantProcess {
  }

  /** A versão publicada de outro processo, com o nome da hora da escolha. */
  record PublishedVersion(String definitionId, String name, int version)
      implements
        ParticipantProcess {

    public PublishedVersion {
      Objects.requireNonNull(definitionId, "definitionId");
      Objects.requireNonNull(name, "name");
    }

    public VersionRef ref() {
      return new VersionRef(definitionId, version);
    }
  }
}
