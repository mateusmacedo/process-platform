'use client';

import { CFormSelect } from '@coreui/react';
import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { ApiError } from '@/shared/api/api-result';
import type {
  InboundCreated,
  InboundKind,
} from '@/shared/api/inbound-integration-contract';
import { INBOUND_KINDS } from '@/shared/api/inbound-integration-contract';
import { inboundErrorMessage } from '@/shared/api/inbound-integration-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import {
  emptyInboundDraft,
  type InboundDraft,
  type InboundProblems,
  inboundCreationFields,
  inboundProblems,
} from './inbound-draft';
import { InboundTargetFields } from './inbound-target-fields';
import {
  INBOUND_BODY_EXAMPLES,
  INBOUND_BODY_NOTES,
  INBOUND_IDEMPOTENCY_WARNING,
  INBOUND_KIND_LABELS,
  INBOUND_KIND_WARNINGS,
} from './inbound-view';

export interface InboundFormDialogProps {
  readonly workspaceId: string;
  readonly onClose: () => void;
  /** Criada: a aba mostra a credencial uma vez, com a resposta da criação. */
  readonly onCreated: (created: InboundCreated) => void;
}

/** Uma chave nova por intenção: a mesma nas tentativas repetidas do mesmo pedido, e outra quando o pedido muda. */
function newIntentKey(): string {
  return crypto.randomUUID();
}

/** A recusa da API com os campos que ela listou, para a pessoa ver qual campo o serviço não aceitou. */
function refusalText(error: ApiError): string {
  const base = inboundErrorMessage(error);
  const details = (error.problem?.fields ?? [])
    .map((field) => field.message.trim())
    .filter((text) => text !== '');
  return details.length === 0 ? base : `${base} ${details.join(' ')}`;
}

/** Criar uma integração de entrada: nome, tipo, o alvo quando cria cartão, e ligada por padrão. */
export function InboundFormDialog({
  workspaceId,
  onClose,
  onCreated,
}: Readonly<InboundFormDialogProps>) {
  const { inboundIntegrations: api } = usePanelApi();
  const [draft, setDraft] = useState<InboundDraft>(emptyInboundDraft);
  const [intentKey, setIntentKey] = useState(newIntentKey);
  const [attempted, setAttempted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  useFormGuard({ value: draft });
  const problems: InboundProblems = attempted ? inboundProblems(draft) : {};

  const changeDraft = (next: InboundDraft) => {
    setDraft(next);
    setIntentKey(newIntentKey());
    setFailure(null);
  };

  const save = async () => {
    setAttempted(true);
    if (saving || Object.keys(inboundProblems(draft)).length > 0) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const result = await api.createIntegration({
      workspaceId,
      idempotencyKey: intentKey,
      ...inboundCreationFields(draft),
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(refusalText(result.error));
      return;
    }
    // NOTE: quem fecha esta janela é a aba, ao trocá-la pela credencial; fechar aqui apagaria o segredo que ela mostra.
    onCreated(result.value);
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmLabel="Criar integração"
      onCancel={onClose}
      onConfirm={save}
      title="Nova integração de entrada"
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
          <label className="form-label" htmlFor="inbound-name">
            Nome
          </label>
          <input
            aria-describedby={problems.name ? 'inbound-name-error' : undefined}
            aria-invalid={problems.name !== undefined}
            className="form-control"
            id="inbound-name"
            onChange={(event) =>
              changeDraft({ ...draft, name: event.target.value })
            }
            type="text"
            value={draft.name}
          />
          {problems.name && (
            <div className="invalid-feedback d-block" id="inbound-name-error">
              {problems.name}
            </div>
          )}
        </div>
        <div className="mb-3">
          <label className="form-label" htmlFor="inbound-kind">
            Tipo
          </label>
          <CFormSelect
            id="inbound-kind"
            onChange={(event) =>
              changeDraft({ ...draft, kind: event.target.value as InboundKind })
            }
            value={draft.kind}
          >
            {INBOUND_KINDS.map((kind) => (
              <option key={kind} value={kind}>
                {INBOUND_KIND_LABELS[kind]}
              </option>
            ))}
          </CFormSelect>
          <p className="form-text">{INBOUND_KIND_WARNINGS[draft.kind]}</p>
          <p className="form-text">
            Corpo do evento: <code>{INBOUND_BODY_EXAMPLES[draft.kind]}</code>.{' '}
            {INBOUND_BODY_NOTES[draft.kind]}
          </p>
        </div>
        {draft.kind === 'CREATE_CARD' && (
          <InboundTargetFields
            boardId={draft.boardId}
            columnId={draft.columnId}
            onBoardChange={(boardId) =>
              changeDraft({ ...draft, boardId, columnId: '' })
            }
            onColumnChange={(columnId) => changeDraft({ ...draft, columnId })}
            problems={problems}
            workspaceId={workspaceId}
          />
        )}
        <div className="mb-3">
          <CheckField
            checked={draft.enabled}
            id="inbound-enabled"
            label="Ligada"
            onChange={(checked) => changeDraft({ ...draft, enabled: checked })}
          />
        </div>
        <p className="form-text">{INBOUND_IDEMPOTENCY_WARNING}</p>
        {failure && (
          <div className="alert alert-danger mb-0" role="alert">
            {failure}
          </div>
        )}
      </form>
    </ConfirmModal>
  );
}
