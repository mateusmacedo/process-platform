'use client';

import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import {
  type AccessApi,
  accessErrorMessage,
  GROUP_NAME_TAKEN,
} from '@/shared/api/access-api';
import {
  GROUP_KINDS,
  GROUP_MAX_MEMBERS,
  type GroupKind,
  type WorkspaceDetails,
  type WorkspaceGroup,
} from '@/shared/api/access-contract';
import type { GroupDraft } from '@/shared/api/access-directory-api';
import type { ApiError, ApiResult } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import { groupPeopleText, savedText, withArticle } from './directory-view';
import { type GroupFormDraft, GroupFormFields } from './group-form-fields';
import { RecordRefusal } from './record-refusal';
import { changedSinceReading } from './stale-reading';

export interface GroupFormDialogProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  /** O agrupamento a alterar; sem ele, a janela cria um. */
  readonly group: WorkspaceGroup | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

function draftOf(group: WorkspaceGroup | null): GroupFormDraft {
  if (group === null) {
    return { kind: GROUP_KINDS[0], name: '', people: new Set() };
  }
  return { kind: group.kind, name: group.name, people: new Set(group.members) };
}

interface GroupRequestParams {
  readonly workspace: WorkspaceDetails;
  readonly group: WorkspaceGroup | null;
  readonly draft: GroupFormDraft;
}

interface GroupRequest {
  readonly workspaceId: string;
  /** Sem ele, o pedido cria o agrupamento. */
  readonly groupId?: string;
  readonly revision?: number;
  readonly kind: GroupKind;
  readonly group: GroupDraft;
}

/** WHY: só vai quem ainda participa do espaço: o `access` recusa o pedido inteiro por uma pessoa que já saiu. */
function groupRequestOf({
  workspace,
  group,
  draft,
}: GroupRequestParams): GroupRequest {
  const people = workspace.members.filter((member) =>
    draft.people.has(member.personId),
  );
  return {
    workspaceId: workspace.id,
    groupId: group?.id,
    revision: group?.revision,
    kind: draft.kind,
    group: {
      name: draft.name.trim(),
      members: people.map((member) => member.personId),
    },
  };
}

interface SaveGroupParams {
  readonly api: AccessApi;
  readonly request: GroupRequest;
  readonly idempotencyKey: string;
}

function saveGroup({
  api,
  request,
  idempotencyKey,
}: SaveGroupParams): Promise<ApiResult<WorkspaceGroup>> {
  const { workspaceId, groupId, revision, kind, group } = request;
  if (groupId === undefined || revision === undefined) {
    return api.createGroup({ workspaceId, kind, group, idempotencyKey });
  }
  return api.updateGroup({
    workspaceId,
    groupId,
    group,
    revision,
    idempotencyKey,
  });
}

/** Criar ou alterar um grupo, cargo ou unidade. O nome repetido é recusado no próprio campo; o resto, num aviso. */
export function GroupFormDialog({
  api,
  workspace,
  group,
  onClose,
  onChanged,
}: Readonly<GroupFormDialogProps>) {
  const toast = useToast();
  const [draft, setDraft] = useState<GroupFormDraft>(() => draftOf(group));
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  useFormGuard({ value: draft });
  const request = groupRequestOf({ workspace, group, draft });
  const intent = useIntentKey(request);
  const editing = group !== null;
  const incomplete =
    draft.name.trim() === '' || draft.people.size > GROUP_MAX_MEMBERS;
  const nameTaken = refusal?.problem?.type === GROUP_NAME_TAKEN;
  const refusalText = refusal === null ? '' : accessErrorMessage(refusal);

  const changeDraft = (next: GroupFormDraft) => {
    setDraft(next);
    setRefusal(null);
  };

  const save = async () => {
    if (saving || incomplete) {
      return;
    }
    setSaving(true);
    setRefusal(null);
    const result = await saveGroup({
      api,
      request,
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
    toast.success(savedText(result.value));
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={incomplete}
      confirmLabel={editing ? 'Salvar alterações' : 'Criar'}
      onCancel={onClose}
      onConfirm={save}
      title={
        group === null
          ? 'Novo grupo, cargo ou unidade'
          : `Editar ${withArticle(group.kind)} ${group.name}`
      }
      visible
    >
      <form
        noValidate
        onSubmit={(event: SubmitEvent<HTMLFormElement>) => {
          event.preventDefault();
          void save();
        }}
      >
        <GroupFormFields
          draft={draft}
          editing={editing}
          members={workspace.members}
          nameProblem={nameTaken ? refusalText : undefined}
          onChange={changeDraft}
        />
        <button aria-hidden="true" hidden tabIndex={-1} type="submit" />
      </form>
      <RecordRefusal
        current={
          group === null
            ? ''
            : `${group.name}: ${groupPeopleText({ workspace, group })}`
        }
        error={nameTaken ? null : refusal}
      />
    </ConfirmModal>
  );
}
