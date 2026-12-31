'use client';

import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import {
  displayNameOf,
  type WorkspaceDetails,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import { attributesText, LEFT_WORKSPACE_TEXT } from './current-values';
import {
  type AttributeProblems,
  type AttributeRow,
  attributeProblems,
  attributesOf,
  rowsOf,
} from './member-attributes-draft';
import { MemberAttributesFields } from './member-attributes-fields';
import { RecordRefusal } from './record-refusal';
import { changedSinceReading } from './stale-reading';

export interface MemberAttributesDialogProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly member: WorkspaceMember;
  /** A pessoa já não está na lista relida. */
  readonly left: boolean;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

const NO_PROBLEMS: ReadonlyMap<number, AttributeProblems> = new Map();

/**
 * Os atributos de um membro no diretório do espaço. A gravação leva todos de uma vez: o que sai da janela sai do
 * membro. O que o formulário já sabe recusar só aparece depois da primeira tentativa.
 */
export function MemberAttributesDialog({
  api,
  workspace,
  member,
  left,
  onClose,
  onChanged,
}: Readonly<MemberAttributesDialogProps>) {
  const toast = useToast();
  const [rows, setRows] = useState<readonly AttributeRow[]>(() =>
    rowsOf(member.attributes),
  );
  const [attempted, setAttempted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  useFormGuard({ value: rows });
  const change = {
    workspaceId: workspace.id,
    personId: member.personId,
    attributes: attributesOf(rows),
    revision: member.revision,
  };
  const intent = useIntentKey(change);
  const name = displayNameOf(member);
  const problems = attributeProblems(rows);

  const save = async () => {
    setAttempted(true);
    if (saving || problems.size > 0) {
      return;
    }
    setSaving(true);
    setRefusal(null);
    const result = await api.changeMemberAttributes({
      ...change,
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
    toast.success(`Atributos de ${name} atualizados.`);
    onClose();
    onChanged();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmLabel="Salvar atributos"
      onCancel={onClose}
      onConfirm={save}
      title={`Atributos de ${name}`}
      visible
    >
      <form
        noValidate
        onSubmit={(event: SubmitEvent<HTMLFormElement>) => {
          event.preventDefault();
          void save();
        }}
      >
        <MemberAttributesFields
          onChange={setRows}
          problems={attempted ? problems : NO_PROBLEMS}
          rows={rows}
        />
        <button aria-hidden="true" hidden tabIndex={-1} type="submit" />
      </form>
      <RecordRefusal
        current={left ? LEFT_WORKSPACE_TEXT : attributesText(member)}
        error={refusal}
      />
    </ConfirmModal>
  );
}
