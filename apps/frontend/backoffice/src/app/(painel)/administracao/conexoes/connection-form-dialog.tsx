'use client';

import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { ConnectionData } from '@/shared/api/connection-contract';
import {
  type ConnectionFailure,
  connectionFailure,
} from '@/shared/api/connection-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import {
  type ConnectionDraft,
  changeOf,
  creationOf,
  type DraftField,
  type DraftProblems,
  draftOf,
  emptyDraft,
  withField,
} from './connection-draft';
import { draftProblems } from './connection-draft-problems';
import { ConnectionFormFields } from './connection-form-fields';

export interface ConnectionFormDialogProps {
  readonly workspaceId: string;
  /** A conexão a editar; sem ela, a janela cria uma. */
  readonly connection: ConnectionData | null;
  readonly onClose: () => void;
  /** A conexão foi gravada: a lista precisa ser lida de novo. */
  readonly onSaved: () => void;
}

function withoutField(
  problems: DraftProblems,
  field: DraftField,
): DraftProblems {
  const others = Object.entries(problems).filter(([name]) => name !== field);
  return Object.fromEntries(others);
}

/**
 * Criar ou editar uma conexão. O que o serviço recusa volta junto do campo, pelo `fields` do corpo de erro, e some
 * quando a pessoa mexe naquele campo; o que o formulário já sabe recusar só aparece depois da primeira tentativa.
 *
 * NOTE: a janela abre por conexão (a tela troca a `key`), então o formulário sempre nasce dos valores dela, com o
 * segredo vazio.
 */
export function ConnectionFormDialog({
  workspaceId,
  connection,
  onClose,
  onSaved,
}: Readonly<ConnectionFormDialogProps>) {
  const { connections: api } = usePanelApi();
  const toast = useToast();
  const [draft, setDraft] = useState<ConnectionDraft>(() =>
    connection === null ? emptyDraft() : draftOf(connection),
  );
  const [attempted, setAttempted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<ConnectionFailure | null>(null);
  const [refused, setRefused] = useState<DraftProblems>({});
  useFormGuard({ value: draft });
  const intent = useIntentKey([
    connection?.connectionId,
    connection?.revision,
    draft,
  ]);
  const editing = connection !== null;
  const tracking = useAbandonReport({
    action: 'create_connection',
    value: editing ? null : draft,
  });
  const own = draftProblems({ draft, connection });
  const problems = attempted ? { ...refused, ...own } : refused;

  const update = (field: DraftField, value: string) => {
    setDraft((current) => withField({ draft: current, field, value }));
    setRefused((current) => withoutField(current, field));
  };

  const save = async () => {
    setAttempted(true);
    if (saving || Object.keys(own).length > 0) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const idempotencyKey = intent.current();
    const result =
      connection === null
        ? await api.createConnection({
            ...creationOf({ workspaceId, draft }),
            idempotencyKey,
          })
        : await api.changeConnection({
            ...changeOf({ connection, draft }),
            idempotencyKey,
          });
    setSaving(false);
    if (!result.ok) {
      const refusal = connectionFailure(result.error);
      setFailure(refusal);
      setRefused(refusal.fieldMessages);
      tracking.failed();
      return;
    }
    intent.renew();
    tracking.succeeded();
    const verb = editing ? 'atualizada' : 'criada';
    toast.success(`Conexão "${result.value.name}" ${verb}.`);
    onSaved();
    onClose();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmLabel={editing ? 'Salvar alterações' : 'Criar conexão'}
      onCancel={onClose}
      onConfirm={save}
      title={editing ? 'Editar conexão' : 'Nova conexão'}
      visible
    >
      <form
        noValidate
        onSubmit={(event: SubmitEvent<HTMLFormElement>) => {
          event.preventDefault();
          void save();
        }}
      >
        <ConnectionFormFields
          draft={draft}
          editing={editing}
          onChange={update}
          problems={problems}
          secretConfigured={connection?.secretConfigured ?? false}
        />
        <button aria-hidden="true" hidden tabIndex={-1} type="submit" />
      </form>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure.message}
        </div>
      )}
    </ConfirmModal>
  );
}
