package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerUsage;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Em quais processos um parceiro é usado: o índice que cada publicação grava,
 * junto por processo, com o nome que o processo tem agora.
 */
final class PartnerUsages {

  /** WHY: o mesmo teto das outras leituras em paralelo do serviço. */
  static final int CONCURRENCY = 4;
  private static final int NAMED_IN_REFUSAL = 5;

  private PartnerUsages() {
  }

  /** Os processos por nome; vazia para o parceiro que nenhum usa. */
  static Uni<List<PartnerUsage>> of(Partners partners, Definitions definitions,
      WorkspaceId workspace, PartnerId partner) {
    return partners.uses(workspace, partner)
        .map(PartnerUsages::versionsByProcess)
        .flatMap(uses -> named(definitions, workspace, uses));
  }

  /** A recusa da remoção, com o nome de até cinco dos processos. */
  static ProcessError refusal(List<PartnerUsage> usages) {
    List<String> names = new ArrayList<>();
    for (PartnerUsage usage : usages) {
      if (names.size() < NAMED_IN_REFUSAL) {
        names.add("\"" + usage.name() + "\"");
      }
    }
    int others = usages.size() - names.size();
    String more = others > 0 ? " e mais " + others : "";
    return ProcessError.partnerInUse("O parceiro não pode sair, porque versões"
        + " publicadas o usam. Processos: " + String.join(", ", names) + more
        + ".");
  }

  private static Map<String, List<Integer>> versionsByProcess(
      List<PartnerUse> uses) {
    Map<String, List<Integer>> versions = new TreeMap<>();
    for (PartnerUse use : uses) {
      versions.computeIfAbsent(use.process().value(),
          process -> new ArrayList<>()).add(use.version());
    }
    versions.values()
        .forEach(numbers -> numbers.sort(Comparator.naturalOrder()));
    return versions;
  }

  private static Uni<List<PartnerUsage>> named(Definitions definitions,
      WorkspaceId workspace, Map<String, List<Integer>> uses) {
    if (uses.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    List<Uni<PartnerUsage>> reads = new ArrayList<>();
    uses.forEach((process, versions) -> reads.add(usage(definitions, workspace,
        new ProcessId(process), versions)));
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(PartnerUsages::byName);
  }

  /** O processo que não se acha aparece pelo id, para o uso nunca sumir. */
  private static Uni<PartnerUsage> usage(Definitions definitions,
      WorkspaceId workspace, ProcessId process, List<Integer> versions) {
    return definitions.find(workspace, process)
        .map(found -> new PartnerUsage(process, found == null
            ? process.value()
            : found.definition().name(), versions));
  }

  private static List<PartnerUsage> byName(List<PartnerUsage> usages) {
    List<PartnerUsage> sorted = new ArrayList<>(usages);
    sorted.sort(Comparator.comparing(PartnerUsage::name)
        .thenComparing(usage -> usage.process().value()));
    return sorted;
  }
}
