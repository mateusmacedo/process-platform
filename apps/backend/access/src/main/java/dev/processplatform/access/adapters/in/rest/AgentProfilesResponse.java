package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentData;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;

/**
 * NOTE: as instruções ao modelo e os motivos de devolução não saem na resposta.
 */
public record AgentProfilesResponse(List<ProfileResponse> items) {

  public record ProfileResponse(String name, int version, String title,
      String description, String objective, String capability,
      List<ProfileReadDataResponse> reads,
      List<ProfileWrittenDataResponse> writes, List<String> actions) {
  }

  public record ProfileReadDataResponse(String id, String title,
      String description,
      String type) {
  }

  /** NOTE: {@code quotedFrom} só existe no dado que copia outro. */
  public record ProfileWrittenDataResponse(String id, String title,
      String description,
      String type,
      @JsonInclude(JsonInclude.Include.NON_NULL) String quotedFrom) {
  }

  static AgentProfilesResponse of(List<AgentProfile> profiles) {
    return new AgentProfilesResponse(
        profiles.stream().map(AgentProfilesResponse::profile).toList());
  }

  private static ProfileResponse profile(AgentProfile profile) {
    return new ProfileResponse(profile.name(), profile.version(),
        profile.title(),
        profile.description(), profile.objective(),
        profile.capability().code(),
        profile.reads().stream().map(AgentProfilesResponse::read).toList(),
        profile.writes().stream().map(AgentProfilesResponse::written)
            .toList(),
        profile.actions().stream().map(AgentAction::code).toList());
  }

  private static ProfileReadDataResponse read(AgentData data) {
    return new ProfileReadDataResponse(data.id(), data.title(),
        data.description(),
        data.type().code());
  }

  private static ProfileWrittenDataResponse written(AgentData data) {
    return new ProfileWrittenDataResponse(data.id(), data.title(),
        data.description(),
        data.type().code(), data.quotedFrom().orElse(null));
  }
}
