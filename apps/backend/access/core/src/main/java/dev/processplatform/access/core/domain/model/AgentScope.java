package dev.processplatform.access.core.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentData;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;

/**
 * O recorte do cadastro: os dados e as ações do perfil que valem para aquele
 * agente, na ordem em que o perfil os declara.
 */
public record AgentScope(List<String> reads, List<String> writes,
    List<AgentAction> actions) {

  public AgentScope {
    reads = List.copyOf(reads);
    writes = List.copyOf(writes);
    actions = List.copyOf(actions);
  }

  /**
   * WHY: o recorte só restringe o perfil (ADR 0067), e um dado que copia outro
   * não se confere sem a fonte dele entre os lidos.
   */
  static AgentScope within(AgentProfile profile, AgentRegistration asked) {
    List<String> reads = chosen("reads", asked.reads(),
        ids(profile.reads()));
    List<String> writes = chosen("writes", asked.writes(),
        ids(profile.writes()));
    requireQuotedSources(profile, reads, writes);
    List<String> actions = chosen("actions", asked.actions(),
        profile.actions().stream().map(AgentAction::code).toList());
    return new AgentScope(reads, writes, profile.actions().stream()
        .filter(action -> actions.contains(action.code())).toList());
  }

  private static List<String> ids(List<AgentData> data) {
    return data.stream().map(AgentData::id).toList();
  }

  private static List<String> chosen(String field, List<String> asked,
      List<String> declared) {
    if (asked.isEmpty()) {
      throw AccessError.invalidField(field, "Escolha ao menos um item");
    }
    Set<String> unique = asked.stream().collect(Collectors.toSet());
    if (unique.size() < asked.size()) {
      throw AccessError.invalidField(field, "Há um item repetido");
    }
    if (!declared.containsAll(unique)) {
      throw AccessError.invalidField(field,
          "Há um item que o perfil não declara");
    }
    return declared.stream().filter(unique::contains).toList();
  }

  private static void requireQuotedSources(AgentProfile profile,
      List<String> reads, List<String> writes) {
    boolean unread = profile.writes().stream()
        .filter(data -> writes.contains(data.id()))
        .map(AgentData::quotedFrom).flatMap(Optional::stream)
        .anyMatch(source -> !reads.contains(source));
    if (unread) {
      throw AccessError.invalidField("writes",
          "Um dado escolhido copia outro que o agente não lê");
    }
  }
}
