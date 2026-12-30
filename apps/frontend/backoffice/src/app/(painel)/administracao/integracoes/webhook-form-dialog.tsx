'use client';

import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { ApiError } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type {
  WebhookCreated,
  WebhookData,
  WebhookEventType,
} from '@/shared/api/webhook-contract';
import {
  WEBHOOK_EVENT_LABELS,
  WEBHOOK_EVENTS,
} from '@/shared/api/webhook-contract';
import { webhookErrorMessage } from '@/shared/api/webhook-errors';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import {
  type DraftProblems,
  draftOf,
  draftProblems,
  emptyDraft,
  fieldsOf,
  type WebhookDraft,
  withEvent,
} from './webhook-draft';

export interface WebhookFormDialogProps {
  readonly workspaceId: string;
  /** A inscrição a alterar; sem ela, a janela cria uma. */
  readonly webhook: WebhookData | null;
  readonly onClose: () => void;
  /** Criada: a tela mostra o segredo uma vez, com a resposta da criação. */
  readonly onCreated: (created: WebhookCreated) => void;
  /** Alterada: a lista precisa ser lida de novo. */
  readonly onChanged: () => void;
}

/** A chave de idempotência da intenção: nova a cada pedido diferente, a mesma nas tentativas repetidas do mesmo. */
function newIntentKey(): string {
  return crypto.randomUUID();
}

/** A recusa da API com os campos que ela listou, para a pessoa ver qual campo o serviço não aceitou. */
function refusalText(error: ApiError): string {
  const fields = error.problem?.fields ?? [];
  const details = fields
    .map((field) => field.message.trim())
    .filter((text) => text !== '');
  const base = webhookErrorMessage(error);
  return details.length === 0 ? base : `${base} ${details.join(' ')}`;
}

/** Criar ou alterar uma inscrição. Os campos que o painel já sabe recusar aparecem depois da primeira tentativa. */
export function WebhookFormDialog({
  workspaceId,
  webhook,
  onClose,
  onCreated,
  onChanged,
}: Readonly<WebhookFormDialogProps>) {
  const { webhooks: api } = usePanelApi();
  const toast = useToast();
  const [draft, setDraft] = useState<WebhookDraft>(() =>
    webhook === null ? emptyDraft() : draftOf(webhook),
  );
  const [intentKey, setIntentKey] = useState(newIntentKey);
  const [attempted, setAttempted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  useFormGuard({ value: draft });
  const editing = webhook !== null;
  const problems: DraftProblems = attempted ? draftProblems(draft) : {};

  const changeDraft = (next: WebhookDraft) => {
    setDraft(next);
    setIntentKey(newIntentKey());
    setFailure(null);
  };

  const updateName = (name: string) => changeDraft({ ...draft, name });
  const updateUrl = (url: string) => changeDraft({ ...draft, url });

  const save = async () => {
    setAttempted(true);
    if (saving || Object.keys(draftProblems(draft)).length > 0) {
      return;
    }
    setSaving(true);
    setFailure(null);
    if (webhook === null) {
      const result = await api.createWebhook({
        workspaceId,
        idempotencyKey: intentKey,
        ...fieldsOf(draft),
      });
      setSaving(false);
      if (!result.ok) {
        setFailure(refusalText(result.error));
        return;
      }
      // NOTE: quem fecha esta janela é a tela, ao trocá-la pelo aviso do segredo; fechar aqui apagaria esse aviso.
      onCreated(result.value);
      return;
    }
    const result = await api.changeWebhook({
      workspaceId,
      webhookId: webhook.id,
      revision: webhook.revision,
      idempotencyKey: intentKey,
      ...fieldsOf(draft),
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(refusalText(result.error));
      return;
    }
    toast.success(`Webhook "${result.value.name}" atualizado.`);
    onChanged();
    onClose();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmLabel={editing ? 'Salvar alterações' : 'Criar webhook'}
      onCancel={onClose}
      onConfirm={save}
      title={editing ? 'Editar webhook' : 'Novo webhook'}
      visible
    >
      <form
        noValidate
        onSubmit={(event: SubmitEvent<HTMLFormElement>) => {
          event.preventDefault();
          void save();
        }}
      >
        <div className="mb-3">
          <label className="form-label" htmlFor="webhook-name">
            Nome
          </label>
          <input
            aria-describedby={problems.name ? 'webhook-name-error' : undefined}
            aria-invalid={problems.name !== undefined}
            className="form-control"
            id="webhook-name"
            onChange={(event) => updateName(event.target.value)}
            type="text"
            value={draft.name}
          />
          {problems.name && (
            <div className="invalid-feedback d-block" id="webhook-name-error">
              {problems.name}
            </div>
          )}
        </div>
        <div className="mb-3">
          <label className="form-label" htmlFor="webhook-url">
            URL de destino
          </label>
          <input
            aria-describedby={problems.url ? 'webhook-url-error' : undefined}
            aria-invalid={problems.url !== undefined}
            className="form-control"
            id="webhook-url"
            inputMode="url"
            onChange={(event) => updateUrl(event.target.value)}
            placeholder="https://exemplo.com/recebe-eventos"
            type="text"
            value={draft.url}
          />
          {problems.url && (
            <div className="invalid-feedback d-block" id="webhook-url-error">
              {problems.url}
            </div>
          )}
        </div>
        <fieldset className="mb-3">
          <legend className="form-label fs-6">Eventos</legend>
          {WEBHOOK_EVENTS.map((event: WebhookEventType) => (
            <CheckField
              checked={draft.events.includes(event)}
              id={`webhook-event-${event}`}
              key={event}
              label={WEBHOOK_EVENT_LABELS[event]}
              onChange={(checked) =>
                changeDraft(withEvent(draft, event, checked))
              }
            />
          ))}
          {problems.events && (
            <div className="text-danger small" role="alert">
              {problems.events}
            </div>
          )}
        </fieldset>
        <CheckField
          checked={draft.enabled}
          id="webhook-enabled"
          label="Ligado: envia os eventos assinados ao destino"
          onChange={(checked) => changeDraft({ ...draft, enabled: checked })}
        />
        <button aria-hidden="true" hidden tabIndex={-1} type="submit" />
      </form>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
