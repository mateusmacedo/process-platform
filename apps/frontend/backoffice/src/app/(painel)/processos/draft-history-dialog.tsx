import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useCallback, useId, useRef, useState } from 'react';
import {
  ComparisonNote,
  RestoreConfirm,
  StaleDraft,
} from './draft-history-notes';
import { DraftHistoryTable } from './draft-history-table';
import type { ProcessSource } from './use-process-versions';
import {
  DRAFT_SIDE,
  REVISION_SIDE,
  useRevisionComparison,
} from './use-revision-comparison';
import { useRevisionHistory } from './use-revision-history';
import { useRevisionRestore } from './use-revision-restore';

export interface DraftHistoryDialogProps {
  readonly source: ProcessSource;
  readonly processId: string;
  /** Há alteração na tela que ainda não foi gravada e se perde ao voltar. */
  readonly unsaved: () => boolean;
  readonly canRestore: boolean;
  /** Reabre o editor com o rascunho que ficou no serviço. */
  readonly onRestored: () => Promise<void>;
  readonly onClose: () => void;
}

/** WHY: depois de uma volta o editor é remontado, e o botão que abriu a janela já é outro. */
function returnFocus(opener: Element | null): void {
  const target = opener?.isConnected ? opener : historyButton();
  if (target instanceof HTMLElement) {
    target.focus();
  }
}

function historyButton(): Element | undefined {
  const buttons = document.querySelectorAll(
    '[aria-label="Ações do editor"] button',
  );
  return [...buttons].find(
    (button) => button.textContent?.trim() === 'Histórico do rascunho',
  );
}

/** As revisões gravadas do rascunho, com a comparação com a atual e a volta a uma delas. */
export function DraftHistoryDialog(props: Readonly<DraftHistoryDialogProps>) {
  const { source, processId, unsaved, canRestore, onRestored, onClose } = props;
  const titleId = useId();
  const title = useRef<HTMLHeadingElement>(null);
  const [opener] = useState(() => document.activeElement);
  const history = useRevisionHistory({ source, processId });
  const comparison = useRevisionComparison({ source, processId });
  const restoring = useRevisionRestore({
    source,
    processId,
    history,
    comparison,
    onRestored,
  });
  const { asking, setAsking, notice, problem, stale } = restoring;

  const close = useCallback(() => {
    onClose();
    returnFocus(opener);
  }, [onClose, opener]);

  return (
    <CModal
      visible
      size="lg"
      aria-labelledby={titleId}
      onClose={close}
      onFocus={(event) => {
        if (event.target === event.currentTarget) {
          title.current?.focus();
        }
      }}
    >
      <CModalHeader>
        <CModalTitle id={titleId} ref={title} tabIndex={-1}>
          Histórico do rascunho
        </CModalTitle>
      </CModalHeader>
      <CModalBody className="d-grid gap-2">
        <output className="d-block small text-success">{notice}</output>
        {problem === null ? null : (
          <p role="alert" className="small text-danger mb-0">
            {problem}
          </p>
        )}
        {stale ? (
          <StaleDraft
            unsaved={unsaved()}
            onReload={() => void restoring.reloadDraft()}
          />
        ) : null}
        {asking === null ? null : (
          <RestoreConfirm
            number={asking}
            unsaved={unsaved()}
            onConfirm={() => void restoring.restore(asking)}
            onCancel={() => setAsking(null)}
          />
        )}
        <DraftHistoryTable
          history={history}
          canRestore={canRestore}
          onCompare={(number) =>
            void comparison.compare({
              from: `${REVISION_SIDE}${number}`,
              to: DRAFT_SIDE,
            })
          }
          onRestore={setAsking}
        />
        <ComparisonNote reading={comparison.reading} />
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" type="button" onClick={close}>
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
