package dev.processplatform.assistance.core.domain.model;

/**
 * Uma sugestão que mudou, sem conteúdo nenhum: quem a pediu, a intenção e a
 * revisão, que cresce a cada gravação visível.
 */
public record SuggestionChange(SuggestionId id, PersonId person,
    SuggestionIntent intent, long revision) {

  /**
   * A própria pessoa, ou quem pode ler as sugestões de outras, menos as que só o
   * autor lê.
   */
  public boolean isVisibleTo(WorkspaceGrants granted) {
    if (person.equals(granted.person())) {
      return intent.permissionsToRead().stream().allMatch(granted::holds);
    }
    return !intent.isReadableByAuthorOnly()
        && granted.holds(intent.permission())
        && granted.holds(AssistancePermission.READ_SUGGESTIONS);
  }
}
