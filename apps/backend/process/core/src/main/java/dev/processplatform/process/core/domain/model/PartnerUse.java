package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/** Uma versão publicada de processo que cita o parceiro. */
public record PartnerUse(ProcessId process, int version) {

  public PartnerUse {
    Objects.requireNonNull(process, "process");
  }
}
