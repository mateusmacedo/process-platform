package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Um processo que usa o parceiro: o nome de agora e os números das versões
 * publicadas que o citam, em ordem crescente.
 */
public record PartnerUsage(ProcessId process, String name,
    List<Integer> versions) {

  public PartnerUsage {
    Objects.requireNonNull(process, "process");
    Objects.requireNonNull(name, "name");
    versions = List.copyOf(versions);
  }
}
