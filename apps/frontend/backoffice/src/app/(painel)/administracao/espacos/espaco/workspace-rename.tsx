'use client';

import { CButton, CFormInput, CFormLabel } from '@coreui/react';
import { useId, useState } from 'react';

import { useSession } from '@/core/session/session-context';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import { ACCESS_NAME_MAX_LENGTH } from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { RecordRefusal } from './record-refusal';
import { changedSinceReading } from './stale-reading';

export interface WorkspaceRenameProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly name: string;
  readonly revision: number;
  readonly onChanged: () => void;
}

/** O botão que abre o diálogo de renomear o espaço; quem chama só o mostra a quem tem `workspace:manage`. */
export function WorkspaceRename({
  api,
  workspaceId,
  name,
  revision,
  onChanged,
}: Readonly<WorkspaceRenameProps>) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <CButton
        color="secondary"
        onClick={() => setOpen(true)}
        size="sm"
        type="button"
        variant="outline"
      >
        Renomear espaço
      </CButton>
      {open && (
        <RenameDialog
          api={api}
          name={name}
          onChanged={onChanged}
          onClose={() => setOpen(false)}
          revision={revision}
          workspaceId={workspaceId}
        />
      )}
    </>
  );
}

interface RenameDialogProps extends WorkspaceRenameProps {
  readonly onClose: () => void;
}

function RenameDialog({
  api,
  workspaceId,
  name,
  revision,
  onChanged,
  onClose,
}: Readonly<RenameDialogProps>) {
  const inputId = useId();
  const toast = useToast();
  const session = useSession();
  const [draft, setDraft] = useState(name);
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  useFormGuard({ value: draft, pristine: name });
  const rename = { workspaceId, name: draft.trim(), revision };
  const intent = useIntentKey(rename);

  const save = async () => {
    setSaving(true);
    setRefusal(null);
    const result = await api.renameWorkspace({
      ...rename,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (changedSinceReading(result.error)) {
        onChanged();
      }
      return;
    }
    intent.renew();
    toast.success(`Espaço renomeado para "${result.value.name}".`);
    onClose();
    onChanged();
    session.recheck?.();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={draft.trim() === ''}
      confirmLabel="Salvar nome"
      onCancel={onClose}
      onConfirm={save}
      title="Renomear o espaço"
      visible
    >
      <CFormLabel htmlFor={inputId}>Nome do espaço</CFormLabel>
      <CFormInput
        id={inputId}
        maxLength={ACCESS_NAME_MAX_LENGTH}
        onChange={(event) => setDraft(event.target.value)}
        value={draft}
      />
      <RecordRefusal current={name} error={refusal} />
    </ConfirmModal>
  );
}
