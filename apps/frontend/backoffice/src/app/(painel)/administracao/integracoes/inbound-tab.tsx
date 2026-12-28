'use client';

import { CButton, CSpinner } from '@coreui/react';
import { Suspense, useState } from 'react';
import { useAppConfig } from '@/core/config/app-config-context';
import { useOptionalSession } from '@/core/session/session-context';
import type {
  InboundCreated,
  InboundIntegrationData,
} from '@/shared/api/inbound-integration-contract';
import {
  INBOUND_INTEGRATION_LIMIT,
  inboundErrorMessage,
} from '@/shared/api/inbound-integration-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { InboundCredentialPanel } from './inbound-credential-panel';
import { InboundFormDialog } from './inbound-form-dialog';
import { InboundReceptionsDialog } from './inbound-receptions-dialog';
import { InboundRemoveDialog } from './inbound-remove-dialog';
import { InboundTable } from './inbound-table';
import { useInboundList } from './use-inbound-list';
import { useInboundTargetNames } from './use-inbound-target-names';

/**
 * A janela aberta sobre a lista. A credencial criada fica fora dela, no estado da aba, para continuar visível depois que
 * a janela de criação fecha.
 */
type InboundDialog =
  | { readonly kind: 'form' }
  | { readonly kind: 'revoke'; readonly integration: InboundIntegrationData }
  | {
      readonly kind: 'receptions';
      readonly integration: InboundIntegrationData;
    };

interface CreatedCredentialProps {
  readonly created: InboundCreated;
  readonly onDismiss: () => void;
}

/** A credencial recém-criada, com o endereço de envio montado com a origem do ambiente. */
function CreatedCredential({
  created,
  onDismiss,
}: Readonly<CreatedCredentialProps>) {
  const { integrationEventsOrigin } = useAppConfig();
  return (
    <InboundCredentialPanel
      created={created}
      onDismiss={onDismiss}
      origin={integrationEventsOrigin}
    />
  );
}

interface InboundContentProps {
  readonly workspaceId: string;
}

/** A aba Entradas, com a lista, a criação, o liga e desliga, a revogação, as recepções e a credencial de uma criação. */
function InboundContent({ workspaceId }: Readonly<InboundContentProps>) {
  const list = useInboundList(workspaceId);
  const names = useInboundTargetNames(
    workspaceId,
    list.items.flatMap((integration) =>
      integration.target === null ? [] : [integration.target],
    ),
  );
  const { inboundIntegrations: api } = usePanelApi();
  const toast = useToast();
  const [dialog, setDialog] = useState<InboundDialog | null>(null);
  const [credential, setCredential] = useState<InboundCreated | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const atLimit = list.items.length >= INBOUND_INTEGRATION_LIMIT;

  const toggle = async (integration: InboundIntegrationData) => {
    setTogglingId(integration.id);
    setNotice(null);
    const enabled = !integration.enabled;
    const result = await api.changeIntegration({
      workspaceId,
      integrationId: integration.id,
      revision: integration.revision,
      idempotencyKey: crypto.randomUUID(),
      name: integration.name,
      enabled,
    });
    setTogglingId(null);
    if (!result.ok) {
      setNotice(inboundErrorMessage(result.error));
      return;
    }
    toast.success(
      `Integração "${integration.name}" ${enabled ? 'ligada' : 'desligada'}.`,
    );
    list.reload();
  };

  const created = (result: InboundCreated) => {
    setDialog(null);
    setCredential(result);
    list.reload();
  };

  return (
    <>
      <div aria-live="polite">
        {notice && (
          <div className="alert alert-danger" role="alert">
            {notice}
          </div>
        )}
        {togglingId !== null && (
          <span className="small text-body-secondary">
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
            Gravando a alteração…
          </span>
        )}
      </div>
      {credential !== null && (
        <Suspense fallback={null}>
          <CreatedCredential
            created={credential}
            onDismiss={() => setCredential(null)}
          />
        </Suspense>
      )}
      <div className="d-flex justify-content-end align-items-center gap-3 mb-3">
        {atLimit && (
          <span className="small text-body-secondary">
            O espaço tem {INBOUND_INTEGRATION_LIMIT} integrações de entrada, o
            limite. Revogue uma para criar outra.
          </span>
        )}
        <CButton
          color="primary"
          disabled={atLimit || list.phase.kind !== 'ready'}
          onClick={() => setDialog({ kind: 'form' })}
          type="button"
        >
          Nova integração
        </CButton>
      </div>
      {list.phase.kind === 'loading' && (
        <LoadingState label="Carregando as integrações de entrada…" />
      )}
      {list.phase.kind === 'failed' && (
        <ErrorState message={list.phase.message} onRetry={list.retry} />
      )}
      {list.phase.kind === 'ready' && list.items.length === 0 && (
        <EmptyState message="Nenhuma integração de entrada neste espaço." />
      )}
      {list.phase.kind === 'ready' && list.items.length > 0 && (
        <InboundTable
          integrations={list.items}
          names={names}
          onReceptions={(integration) =>
            setDialog({ kind: 'receptions', integration })
          }
          onRevoke={(integration) => setDialog({ kind: 'revoke', integration })}
          onToggle={(integration) => void toggle(integration)}
          togglingId={togglingId}
        />
      )}
      {dialog?.kind === 'form' && (
        <InboundFormDialog
          onClose={() => setDialog(null)}
          onCreated={created}
          workspaceId={workspaceId}
        />
      )}
      {dialog?.kind === 'revoke' && (
        <InboundRemoveDialog
          integration={dialog.integration}
          key={dialog.integration.id}
          onClose={() => setDialog(null)}
          onRevoked={() => {
            // NOTE: a credencial revogada sai da tela junto com a integração, para o segredo não ficar visível.
            setCredential((current) =>
              current?.integration.id === dialog.integration.id
                ? null
                : current,
            );
            list.reload();
          }}
          workspaceId={workspaceId}
        />
      )}
      {dialog?.kind === 'receptions' && (
        <InboundReceptionsDialog
          integration={dialog.integration}
          key={dialog.integration.id}
          onClose={() => setDialog(null)}
          workspaceId={workspaceId}
        />
      )}
    </>
  );
}

/**
 * A aba Entradas: as integrações de evento de fora do workspace ativo. Quem administra o espaço (`workspace:manage`,
 * conferida pelo menu e pela rota) cria, liga, desliga, revoga e vê as recepções.
 */
export function InboundTab() {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as integrações." />
    );
  }
  return <InboundContent key={workspaceId} workspaceId={workspaceId} />;
}
