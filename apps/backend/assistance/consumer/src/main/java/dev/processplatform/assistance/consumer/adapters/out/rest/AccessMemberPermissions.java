package dev.processplatform.assistance.consumer.adapters.out.rest;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.machine.client.WorkspaceStatusAnswers;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

/**
 * Pergunta ao {@code access}. O que não é uma resposta nem a exclusão do espaço
 * vale como sem resposta, e nada é enviado ao fornecedor.
 */
@ApplicationScoped
public class AccessMemberPermissions implements MemberPermissions {

  private static final Logger LOG = Logger
      .getLogger(AccessMemberPermissions.class);

  private static final String SERVICE = "assistance-consumer";

  private final MemberPermissionsClient access;
  private final MetricLines metrics;

  @Inject
  AccessMemberPermissions(@RestClient MemberPermissionsClient access) {
    this(access, MetricLines.ofThisApplication());
  }

  AccessMemberPermissions(MemberPermissionsClient access, MetricLines metrics) {
    this.access = access;
    this.metrics = metrics;
  }

  @Override
  public Uni<MemberAccess> of(WorkspaceId workspace, PersonId person) {
    return access.of(workspace.value(), person.value(), null)
        .map(AccessMemberPermissions::granted)
        .onFailure().recoverWithUni(this::goneOrFailed)
        .onFailure()
        .recoverWithItem(failure -> unavailable(workspace, failure));
  }

  private Uni<MemberAccess> goneOrFailed(Throwable failure) {
    return WorkspaceStatusAnswers
        .isDeleted(Uni.createFrom().failure(failure))
        .map(deleted -> (MemberAccess) new MemberAccess.WorkspaceGone());
  }

  private static MemberAccess granted(
      MemberPermissionsClient.Permissions found) {
    Set<AssistancePermission> permissions = EnumSet
        .noneOf(AssistancePermission.class);
    for (String code : found.permissions()) {
      AssistancePermission.of(code).ifPresent(permissions::add);
    }
    return new MemberAccess.Granted(permissions);
  }

  private MemberAccess unavailable(WorkspaceId workspace, Throwable failure) {
    String reason = reasonOf(failure);
    LOG.warnf("Access unavailable service=%s reason=%s workspaceId=%s", SERVICE,
        reason, workspace.value());
    metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1, Map.of("reason", reason));
    return new MemberAccess.Unavailable();
  }

  // WHY: só o status ou o tipo, porque a mensagem de uma falha de leitura pode
  // citar o corpo que o access respondeu.
  private static String reasonOf(Throwable failure) {
    if (failure instanceof WebApplicationException answered) {
      return "status_" + answered.getResponse().getStatus();
    }
    return failure.getClass().getSimpleName();
  }
}
