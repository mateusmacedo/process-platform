'use client';

import { CButton } from '@coreui/react';
import { useCallback } from 'react';
import type {
  InboundIntegrationData,
  InboundReception,
} from '@/shared/api/inbound-integration-contract';
import { inboundErrorMessage } from '@/shared/api/inbound-integration-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { usePagedList } from '@/shared/hooks/use-paged-list';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { INBOUND_OUTCOME_LABELS, inboundKindLabel } from './inbound-view';

export interface InboundReceptionsDialogProps {
  readonly workspaceId: string;
  readonly integration: InboundIntegrationData;
  readonly onClose: () => void;
}

function formatInstant(value: string): string {
  return new Date(value).toLocaleString('pt-BR');
}

/** `null` no contrato é só ausência: a tela mostra um traço, e não um texto que o serviço não mandou. */
function textOrDash(value: string | null): string {
  return value === null || value === '' ? '—' : value;
}

function ReceptionRow({
  reception,
}: Readonly<{ reception: InboundReception }>) {
  return (
    <tr>
      <td>{formatInstant(reception.receivedAt)}</td>
      <td>{inboundKindLabel(reception.kind)}</td>
      <td>{INBOUND_OUTCOME_LABELS[reception.outcome]}</td>
      <td>{reception.senderKey}</td>
      <td>{textOrDash(reception.summary)}</td>
      <td>{textOrDash(reception.reason)}</td>
    </tr>
  );
}

/**
 * As recepções de uma integração, da mais recente para a mais antiga, com "carregar mais". Só este diálogo lê as
 * recepções: a lista de integrações não pede uma por linha.
 */
export function InboundReceptionsDialog({
  workspaceId,
  integration,
  onClose,
}: Readonly<InboundReceptionsDialogProps>) {
  const { inboundIntegrations: api } = usePanelApi();
  const readPage = useCallback(
    (cursor?: string) =>
      api.listReceptions({
        workspaceId,
        integrationId: integration.id,
        cursor,
      }),
    [api, workspaceId, integration.id],
  );
  const list = usePagedList({ readPage, messageOf: inboundErrorMessage });

  return (
    <ConfirmModal
      cancelLabel="Fechar"
      confirmLabel="Atualizar"
      onCancel={onClose}
      onConfirm={list.reload}
      title={`Recepções de "${integration.name}"`}
      visible
    >
      {list.phase.kind === 'loading' && (
        <LoadingState label="Carregando as recepções…" />
      )}
      {list.phase.kind === 'failed' && (
        <ErrorState message={list.phase.message} onRetry={list.retry} />
      )}
      {list.phase.kind === 'ready' && list.items.length === 0 && (
        <EmptyState message="Nenhuma recepção ainda. Elas aparecem quando um evento chega por esta integração." />
      )}
      {list.phase.kind === 'ready' && list.items.length > 0 && (
        <div className="table-responsive">
          <table className="table table-sm align-middle">
            <caption className="visually-hidden">
              Recepções da integração
            </caption>
            <thead>
              <tr>
                <th scope="col">Recebida em</th>
                <th scope="col">Tipo</th>
                <th scope="col">Resultado</th>
                <th scope="col">Chave do remetente</th>
                <th scope="col">Resumo</th>
                <th scope="col">Motivo</th>
              </tr>
            </thead>
            <tbody>
              {list.items.map((reception) => (
                <ReceptionRow
                  key={`${reception.receivedAt}-${reception.senderKey}`}
                  reception={reception}
                />
              ))}
            </tbody>
          </table>
        </div>
      )}
      {list.hasMore && (
        <CButton
          color="secondary"
          disabled={list.loadingMore}
          onClick={list.loadMore}
          type="button"
          variant="ghost"
        >
          Carregar mais
        </CButton>
      )}
    </ConfirmModal>
  );
}
