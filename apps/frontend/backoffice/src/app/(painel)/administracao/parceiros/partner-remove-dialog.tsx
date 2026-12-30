'use client';

import { useState } from 'react';

import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData } from '@/shared/api/partner-contract';
import {
  isPartnerInUse,
  partnerErrorMessage,
} from '@/shared/api/partner-errors';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { PartnerUsage } from './partner-usage';

export interface PartnerRemoveDialogProps {
  readonly api: PartnerApi;
  readonly partner: PartnerData;
  readonly onClose: () => void;
  /** O parceiro saiu: a lista precisa ser lida de novo. */
  readonly onRemoved: () => void;
}

/** Remove o parceiro; a recusa do serviço deixa a janela aberta com o motivo e, no que está em uso, os processos. */
export function PartnerRemoveDialog({
  api,
  partner,
  onClose,
  onRemoved,
}: Readonly<PartnerRemoveDialogProps>) {
  const toast = useToast();
  const [removing, setRemoving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const [inUse, setInUse] = useState(false);
  const { workspaceId, partnerId, revision, name } = partner;
  const removal = { workspaceId, partnerId, revision };
  const intent = useIntentKey(removal);

  const remove = async () => {
    setRemoving(true);
    setFailure(null);
    setInUse(false);
    const result = await api.removePartner({
      ...removal,
      idempotencyKey: intent.current(),
    });
    setRemoving(false);
    if (!result.ok) {
      setFailure(partnerErrorMessage(result.error));
      setInUse(isPartnerInUse(result.error));
      return;
    }
    intent.renew();
    toast.success(`Parceiro "${name}" removido.`);
    onRemoved();
    onClose();
  };

  return (
    <ConfirmModal
      busy={removing}
      confirmColor="danger"
      confirmLabel="Remover"
      onCancel={onClose}
      onConfirm={remove}
      title="Remover parceiro"
      visible
    >
      <p className="mb-0">
        O parceiro {name} sairá do espaço, com a descrição dele. O nome fica
        livre para outro parceiro do mesmo tipo.
      </p>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
      {inUse && (
        <div className="mt-2">
          <PartnerUsage api={api} partner={partner} />
        </div>
      )}
    </ConfirmModal>
  );
}
