'use client';

import { useState } from 'react';

import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData } from '@/shared/api/partner-contract';
import { partnerErrorMessage } from '@/shared/api/partner-errors';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

export interface PartnerRemoveDialogProps {
  readonly api: PartnerApi;
  readonly partner: PartnerData;
  readonly onClose: () => void;
  /** O parceiro saiu: a lista precisa ser lida de novo. */
  readonly onRemoved: () => void;
}

/** Remove o parceiro; a recusa do serviço deixa a janela aberta com o motivo. */
export function PartnerRemoveDialog({
  api,
  partner,
  onClose,
  onRemoved,
}: Readonly<PartnerRemoveDialogProps>) {
  const toast = useToast();
  const [removing, setRemoving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const { workspaceId, partnerId, revision, name } = partner;

  const remove = async () => {
    setRemoving(true);
    setFailure(null);
    const result = await api.removePartner({
      workspaceId,
      partnerId,
      revision,
    });
    setRemoving(false);
    if (!result.ok) {
      setFailure(partnerErrorMessage(result.error));
      return;
    }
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
    </ConfirmModal>
  );
}
