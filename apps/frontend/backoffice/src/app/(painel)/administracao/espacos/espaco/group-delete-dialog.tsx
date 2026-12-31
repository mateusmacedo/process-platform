'use client';

import { useState } from 'react';

import type { AccessApi } from '@/shared/api/access-api';
import type {
  WorkspaceDetails,
  WorkspaceGroup,
} from '@/shared/api/access-contract';
import { GROUP_KIND_LABELS } from '@/shared/api/access-group-labels';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import {
  deletedText,
  groupPeopleText,
  toThisText,
  withArticle,
} from './directory-view';
import { RecordRefusal } from './record-refusal';
import { changedSinceReading } from './stale-reading';

export interface GroupDeleteDialogProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly group: WorkspaceGroup;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

/** A confirmação de excluir um grupo, cargo ou unidade; o `access` a aceita mesmo com pessoas nele. */
export function GroupDeleteDialog({
  api,
  workspace,
  group,
  onClose,
  onChanged,
}: Readonly<GroupDeleteDialogProps>) {
  const toast = useToast();
  const [deleting, setDeleting] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const kindName = GROUP_KIND_LABELS[group.kind].singular.toLowerCase();
  const removal = {
    workspaceId: workspace.id,
    groupId: group.id,
    revision: group.revision,
  };
  const intent = useIntentKey(removal);

  const confirm = async () => {
    setDeleting(true);
    setRefusal(null);
    const result = await api.deleteGroup({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setDeleting(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (changedSinceReading(result.error)) {
        onChanged();
      }
      return;
    }
    intent.renew();
    toast.success(deletedText(group));
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={deleting}
      confirmColor="danger"
      confirmLabel={deleting ? 'Excluindo…' : `Excluir ${kindName}`}
      onCancel={onClose}
      onConfirm={confirm}
      title={`Excluir ${withArticle(group.kind)}`}
      visible
    >
      <p>
        Você vai excluir {withArticle(group.kind)} <strong>{group.name}</strong>
        . As pessoas continuam no espaço, com os mesmos papéis, mas deixam de
        responder pelas tarefas indicadas {toThisText(group.kind)}.
      </p>
      <p className="mb-0">A exclusão não pode ser desfeita por esta tela.</p>
      <RecordRefusal
        current={`${group.name}: ${groupPeopleText({ workspace, group })}`}
        error={refusal}
      />
    </ConfirmModal>
  );
}
