package dev.processplatform.assistance.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.GateReason;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import io.smallrye.mutiny.Uni;

/**
 * Se quem pediu ainda pode ver o processo e fazer o que a intenção faz, ou a
 * razão para parar.
 */
final class MemberCheck {

  private final MemberPermissions permissions;

  MemberCheck(MemberPermissions permissions) {
    this.permissions = Objects.requireNonNull(permissions, "permissions");
  }

  Uni<Optional<GateReason>> denialFor(Suggestion suggestion) {
    return permissions.of(suggestion.workspace(), suggestion.person())
        .map(access -> denial(access, suggestion));
  }

  private static Optional<GateReason> denial(MemberAccess access,
      Suggestion suggestion) {
    return switch (access) {
      case MemberAccess.WorkspaceGone gone ->
        Optional.of(GateReason.WORKSPACE_DELETED);
      case MemberAccess.Unavailable unavailable ->
        Optional.of(GateReason.ACCESS_UNAVAILABLE);
      case MemberAccess.Granted granted -> granted.permissions()
          .contains(AssistancePermission.READ_PROCESSES)
          && granted.permissions().contains(suggestion.intent().permission())
              ? Optional.empty()
              : Optional.of(GateReason.PERMISSION_REVOKED);
    };
  }
}
