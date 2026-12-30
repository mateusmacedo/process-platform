'use client';

import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { ApiResult } from '@/shared/api/api-result';
import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData } from '@/shared/api/partner-contract';
import {
  partnerErrorMessage,
  refusedPartnerName,
} from '@/shared/api/partner-errors';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';
import {
  hasProblem,
  type PartnerDraft,
  type PartnerProblems,
  partnerDraftOf,
  partnerDraftProblems,
  tidyPartnerDraft,
} from './partner-draft';
import { PartnerFormFields } from './partner-form-fields';

const CREATION_TEXTS = {
  title: 'Novo parceiro',
  confirm: 'Criar parceiro',
  done: 'criado',
};

const EDITION_TEXTS = {
  title: 'Editar parceiro',
  confirm: 'Salvar alterações',
  done: 'atualizado',
};

export interface PartnerFormDialogProps {
  readonly api: PartnerApi;
  readonly workspaceId: string;
  /** O parceiro a editar; sem ele, a janela cria um. */
  readonly partner: PartnerData | null;
  readonly onClose: () => void;
  /** O parceiro foi gravado: a lista precisa ser lida de novo. */
  readonly onSaved: () => void;
}

interface SavingParams {
  readonly api: PartnerApi;
  readonly workspaceId: string;
  readonly partner: PartnerData | null;
  readonly draft: PartnerDraft;
  readonly idempotencyKey: string;
}

function savePartner({
  api,
  workspaceId,
  partner,
  draft,
  idempotencyKey,
}: SavingParams): Promise<ApiResult<PartnerData>> {
  const { type, name, description } = tidyPartnerDraft(draft);
  if (partner === null) {
    return api.createPartner({
      workspaceId,
      type,
      name,
      description: description === '' ? undefined : description,
      idempotencyKey,
    });
  }
  const { partnerId, revision } = partner;
  return api.changePartner({
    workspaceId,
    partnerId,
    revision,
    name,
    description,
    idempotencyKey,
  });
}

/**
 * Criar ou editar um parceiro. O que o formulário já sabe recusar aparece depois da primeira tentativa, e o nome
 * repetido, que só o serviço sabe, volta junto do campo e some quando a pessoa muda o nome ou o tipo.
 *
 * NOTE: a janela abre por parceiro (a tela troca a `key`), então o formulário sempre nasce dos valores dele.
 */
export function PartnerFormDialog({
  api,
  workspaceId,
  partner,
  onClose,
  onSaved,
}: Readonly<PartnerFormDialogProps>) {
  const toast = useToast();
  const [draft, setDraft] = useState(() => partnerDraftOf(partner));
  const [attempted, setAttempted] = useState(false);
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const [refusedName, setRefusedName] = useState<string>();
  useFormGuard({ value: draft });
  const intent = useIntentKey([partner?.partnerId, partner?.revision, draft]);
  const tracking = useAbandonReport({
    action: 'create_partner',
    value: partner === null ? draft : null,
  });
  const texts = partner === null ? CREATION_TEXTS : EDITION_TEXTS;
  const own = partnerDraftProblems(draft);
  const shown: PartnerProblems = attempted ? own : {};

  const update = (change: Partial<PartnerDraft>) => {
    setDraft((current) => ({ ...current, ...change }));
    if (change.name !== undefined || change.type !== undefined) {
      setRefusedName(undefined);
    }
  };

  const save = async () => {
    setAttempted(true);
    if (saving || hasProblem(own)) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const result = await savePartner({
      api,
      workspaceId,
      partner,
      draft,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(partnerErrorMessage(result.error));
      setRefusedName(refusedPartnerName(result.error));
      tracking.failed();
      return;
    }
    intent.renew();
    tracking.succeeded();
    toast.success(`Parceiro "${result.value.name}" ${texts.done}.`);
    onSaved();
    onClose();
  };

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    void save();
  };

  return (
    <ConfirmModal
      busy={saving}
      confirmLabel={texts.confirm}
      onCancel={onClose}
      onConfirm={save}
      title={texts.title}
      visible
    >
      <form noValidate onSubmit={submit}>
        <PartnerFormFields
          draft={draft}
          editing={partner !== null}
          onChange={update}
          problems={{ ...shown, name: shown.name ?? refusedName }}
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
