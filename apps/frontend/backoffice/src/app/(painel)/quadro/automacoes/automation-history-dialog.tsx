'use client';

import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useCallback, useEffect, useId, useState } from 'react';

import type { AutomationData } from '@/shared/api/automation-contract';
import type { AutomationExecutionData } from '@/shared/api/automation-execution-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import {
  actionKindLabel,
  eventLabel,
  formatInstant,
  outcomeLabel,
  reasonLabel,
  statusLabel,
} from './automation-history-labels';

export interface AutomationHistoryDialogProps {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly automation: AutomationData;
  readonly onClose: () => void;
}

/**
 * O histórico de execuções de uma automação, uma página por vez: cada execução mostra a situação e o resultado de cada
 * ação. Quem lê o quadro vê o histórico; nada aqui grava.
 */
export function AutomationHistoryDialog(
  props: Readonly<AutomationHistoryDialogProps>,
) {
  const { workspaceId, boardId, automation, onClose } = props;
  const { automations: api } = usePanelApi();
  const titleId = useId();
  const [items, setItems] = useState<readonly AutomationExecutionData[]>([]);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [failure, setFailure] = useState<string | null>(null);

  const loadPage = useCallback(
    async (cursor: string | undefined) => {
      setLoading(true);
      setFailure(null);
      const response = await api.listExecutions({
        workspaceId,
        boardId,
        automationId: automation.id,
        cursor,
      });
      setLoading(false);
      if (!response.ok) {
        setFailure(boardErrorMessage(response.error));
        return;
      }
      setItems((current) =>
        cursor === undefined
          ? response.value.items
          : [...current, ...response.value.items],
      );
      setNextCursor(response.value.nextCursor);
    },
    [api, automation.id, boardId, workspaceId],
  );

  useEffect(() => {
    void loadPage(undefined);
  }, [loadPage]);

  return (
    <CModal aria-labelledby={titleId} onClose={onClose} size="lg" visible>
      <CModalHeader closeButton>
        <CModalTitle id={titleId}>
          {`Histórico de "${automation.name}"`}
        </CModalTitle>
      </CModalHeader>
      <CModalBody>
        <HistoryBody
          failure={failure}
          items={items}
          loading={loading}
          nextCursor={nextCursor}
          onMore={() => void loadPage(nextCursor ?? undefined)}
          onRetry={() => void loadPage(nextCursor ?? undefined)}
        />
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" onClick={onClose} type="button">
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}

interface HistoryBodyProps {
  readonly failure: string | null;
  readonly items: readonly AutomationExecutionData[];
  readonly loading: boolean;
  readonly nextCursor: string | null;
  readonly onMore: () => void;
  readonly onRetry: () => void;
}

/** Os estados da lista: carregando a primeira página, erro sem nada para mostrar, vazio, ou as execuções. */
function HistoryBody({
  failure,
  items,
  loading,
  nextCursor,
  onMore,
  onRetry,
}: Readonly<HistoryBodyProps>) {
  if (items.length === 0 && failure !== null) {
    return <ErrorState busy={loading} message={failure} onRetry={onRetry} />;
  }
  if (items.length === 0 && loading) {
    return <LoadingState label="Carregando o histórico…" rows={3} />;
  }
  if (items.length === 0) {
    return <EmptyState message="Esta automação ainda não rodou." />;
  }
  return (
    <>
      {failure !== null && (
        <div className="alert alert-danger" role="alert">
          {failure}
        </div>
      )}
      <ExecutionList items={items} />
      {nextCursor !== null && (
        <div className="text-center mt-3">
          <CButton
            color="secondary"
            disabled={loading}
            onClick={onMore}
            type="button"
            variant="outline"
          >
            {loading ? 'Carregando…' : 'Carregar mais'}
          </CButton>
        </div>
      )}
    </>
  );
}

function ExecutionList({
  items,
}: Readonly<{ items: readonly AutomationExecutionData[] }>) {
  return (
    <ol className="list-unstyled mb-0">
      {items.map((execution) => (
        <li
          className="border-bottom py-2"
          key={`${execution.at}-${execution.eventId}`}
        >
          <div className="fw-semibold">
            {formatInstant(execution.at)} · {eventLabel(execution.eventType)}
          </div>
          <div className="small">
            Situação: {statusLabel(execution.status)}
            {execution.reason !== null && (
              <> · {reasonLabel(execution.reason)}</>
            )}
          </div>
          {execution.actions.length > 0 && (
            <ol className="small mt-1 mb-0">
              {execution.actions.map((action) => (
                <li key={action.position}>
                  {actionKindLabel(action.kind)}: {outcomeLabel(action.outcome)}
                  {action.reason !== null && <> ({action.reason})</>}
                </li>
              ))}
            </ol>
          )}
        </li>
      ))}
    </ol>
  );
}
