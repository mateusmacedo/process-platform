'use client';

import { useState } from 'react';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

export interface WebhookSecretDialogProps {
  readonly webhookName: string;
  /** O segredo da criação; `null` quando a repetição não o devolve, e então ele não pode ser mostrado de novo. */
  readonly secret: string | null;
  /** Fecha a janela; quem chama tira o segredo da memória ao fechar. */
  readonly onClose: () => void;
}

const COPIED_TEXT = 'Segredo copiado.';
const COPY_FAILED_TEXT =
  'Não foi possível copiar. Selecione o texto e copie manualmente.';

/**
 * WHY: o segredo volta só na resposta da criação e a tela não o guarda em lugar nenhum além desta janela: não há
 * "revelar" nem "girar", porque a API não tem rotação.
 */
export function WebhookSecretDialog({
  webhookName,
  secret,
  onClose,
}: Readonly<WebhookSecretDialogProps>) {
  const [copyStatus, setCopyStatus] = useState('');

  const copy = async (value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopyStatus(COPIED_TEXT);
    } catch {
      setCopyStatus(COPY_FAILED_TEXT);
    }
  };

  return (
    <ConfirmModal
      confirmLabel="Já guardei o segredo"
      onCancel={onClose}
      onConfirm={onClose}
      title={`Webhook "${webhookName}" criado`}
      visible
    >
      {secret === null ? (
        <p className="mb-0" role="alert">
          O segredo já foi mostrado na criação e não pode ser mostrado de novo.
          Se ele se perdeu, exclua este webhook e crie outro: a API não tem como
          trocar o segredo de uma inscrição.
        </p>
      ) : (
        <>
          <p className="fw-semibold text-danger">
            Guarde agora: este segredo não será mostrado de novo.
          </p>
          <label className="form-label" htmlFor="webhook-secret">
            Segredo de assinatura
          </label>
          <div className="input-group mb-2">
            <input
              autoComplete="off"
              className="form-control font-monospace"
              id="webhook-secret"
              readOnly
              spellCheck={false}
              type="text"
              value={secret}
            />
            <button
              className="btn btn-outline-secondary"
              onClick={() => void copy(secret)}
              type="button"
            >
              Copiar
            </button>
          </div>
          <div aria-live="polite" className="small text-body-secondary">
            {copyStatus}
          </div>
        </>
      )}
    </ConfirmModal>
  );
}
