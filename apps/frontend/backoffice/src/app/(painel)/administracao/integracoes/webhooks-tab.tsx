'use client';

import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type {
  WebhookCreated,
  WebhookData,
} from '@/shared/api/webhook-contract';
import { webhookErrorMessage } from '@/shared/api/webhook-errors';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { useWebhookList } from './use-webhook-list';
import { WebhookDeliveriesDialog } from './webhook-deliveries-dialog';
import { WebhookFormDialog } from './webhook-form-dialog';
import { WebhookRemoveDialog } from './webhook-remove-dialog';
import { WebhookSecretDialog } from './webhook-secret-dialog';
import { WebhookTable } from './webhook-table';

/**
 * A janela aberta sobre a lista. O segredo da criação vive só aqui, e some quando a janela fecha; ele não entra em URL,
 * armazenamento nem log.
 */
type WebhookDialog =
  | { readonly kind: 'form'; readonly webhook: WebhookData | null }
  | { readonly kind: 'remove'; readonly webhook: WebhookData }
  | { readonly kind: 'deliveries'; readonly webhook: WebhookData }
  | {
      readonly kind: 'secret';
      readonly webhookName: string;
      readonly secret: string | null;
    };

interface WebhookBodyProps {
  readonly list: ReturnType<typeof useWebhookList>;
  readonly onCreate: () => void;
  readonly onEdit: (webhook: WebhookData) => void;
  readonly onToggle: (webhook: WebhookData) => void;
  readonly onDeliveries: (webhook: WebhookData) => void;
  readonly onRemove: (webhook: WebhookData) => void;
}

function NewWebhookButton({
  onClick,
}: Readonly<{ readonly onClick: () => void }>) {
  return (
    <CButton color="primary" onClick={onClick} type="button">
      Novo webhook
    </CButton>
  );
}

function WebhookBody({
  list,
  onCreate,
  onEdit,
  onToggle,
  onDeliveries,
  onRemove,
}: Readonly<WebhookBodyProps>) {
  const { phase, items } = list;
  useScreenReady(phase.kind !== 'ready');
  if (phase.kind === 'loading') {
    return <LoadingState label="Carregando os webhooks…" />;
  }
  if (phase.kind === 'failed') {
    return <ErrorState message={phase.message} onRetry={list.retry} />;
  }
  if (items.length === 0) {
    return (
      <EmptyState message="Nenhum webhook neste espaço.">
        <NewWebhookButton onClick={onCreate} />
      </EmptyState>
    );
  }
  return (
    <>
      <div className="d-flex justify-content-end mb-3">
        <NewWebhookButton onClick={onCreate} />
      </div>
      <WebhookTable
        onDeliveries={onDeliveries}
        onEdit={onEdit}
        onRemove={onRemove}
        onToggle={onToggle}
        webhooks={items}
      />
    </>
  );
}

interface WebhookDialogsProps {
  readonly workspaceId: string;
  readonly dialog: WebhookDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
  readonly onCreated: (created: WebhookCreated) => void;
}

function WebhookDialogs({
  workspaceId,
  dialog,
  onClose,
  onChanged,
  onCreated,
}: Readonly<WebhookDialogsProps>) {
  if (dialog === null) {
    return null;
  }
  if (dialog.kind === 'secret') {
    return (
      <WebhookSecretDialog
        onClose={onClose}
        secret={dialog.secret}
        webhookName={dialog.webhookName}
      />
    );
  }
  if (dialog.kind === 'deliveries') {
    return (
      <WebhookDeliveriesDialog
        onClose={onClose}
        webhook={dialog.webhook}
        workspaceId={workspaceId}
      />
    );
  }
  if (dialog.kind === 'remove') {
    return (
      <WebhookRemoveDialog
        key={dialog.webhook.id}
        onClose={onClose}
        onRemoved={onChanged}
        webhook={dialog.webhook}
        workspaceId={workspaceId}
      />
    );
  }
  return (
    <WebhookFormDialog
      key={dialog.webhook?.id ?? 'new'}
      onChanged={onChanged}
      onClose={onClose}
      onCreated={onCreated}
      webhook={dialog.webhook}
      workspaceId={workspaceId}
    />
  );
}

interface WebhookContentProps {
  readonly workspaceId: string;
}

function WebhookContent({ workspaceId }: Readonly<WebhookContentProps>) {
  const list = useWebhookList(workspaceId);
  const { webhooks: api } = usePanelApi();
  const toast = useToast();
  const [dialog, setDialog] = useState<WebhookDialog | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [togglingId, setTogglingId] = useState<string | null>(null);

  const toggle = async (webhook: WebhookData) => {
    setTogglingId(webhook.id);
    setNotice(null);
    const enabled = !webhook.enabled;
    const result = await api.changeWebhook({
      workspaceId,
      webhookId: webhook.id,
      revision: webhook.revision,
      idempotencyKey: crypto.randomUUID(),
      name: webhook.name,
      url: webhook.url,
      events: webhook.events,
      enabled,
    });
    setTogglingId(null);
    if (!result.ok) {
      setNotice(webhookErrorMessage(result.error));
      return;
    }
    toast.success(
      `Webhook "${webhook.name}" ${enabled ? 'ligado' : 'desligado'}.`,
    );
    list.reload();
  };

  const created = (result: WebhookCreated) => {
    setDialog({
      kind: 'secret',
      webhookName: result.webhook.name,
      secret: result.secret,
    });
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
      <WebhookBody
        list={list}
        onCreate={() => setDialog({ kind: 'form', webhook: null })}
        onDeliveries={(webhook) => setDialog({ kind: 'deliveries', webhook })}
        onEdit={(webhook) => setDialog({ kind: 'form', webhook })}
        onRemove={(webhook) => setDialog({ kind: 'remove', webhook })}
        onToggle={(webhook) => void toggle(webhook)}
      />
      <WebhookDialogs
        dialog={dialog}
        onChanged={list.reload}
        onClose={() => setDialog(null)}
        onCreated={created}
        workspaceId={workspaceId}
      />
    </>
  );
}

/**
 * A aba Webhooks: as inscrições de saída do workspace ativo, no serviço `integration`. Quem administra o
 * espaço (`workspace:manage`, conferida pelo menu e pela rota) cria, altera, liga ou desliga, exclui e reenvia.
 */
export function WebhooksTab() {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as integrações." />
    );
  }
  return <WebhookContent key={workspaceId} workspaceId={workspaceId} />;
}
