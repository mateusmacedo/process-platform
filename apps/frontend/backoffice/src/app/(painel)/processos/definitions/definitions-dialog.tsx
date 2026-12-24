import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
  CTab,
  CTabContent,
  CTabList,
  CTabPanel,
  CTabs,
} from '@coreui/react';
import { useId, useState } from 'react';

import { HistoryActions } from '../editor-toolbar';
import type { DefinitionsTabProps } from './definitions-types';
import { ErrorsTab } from './errors-tab';
import { ItemsTab } from './items-tab';

const ITEMS_TAB = 'items';
const ERRORS_TAB = 'errors';

export interface DefinitionsDialogProps extends DefinitionsTabProps {
  readonly onClose: () => void;
}

/**
 * As definições do processo principal: itens de dados, erros e definições de evento reutilizáveis. Cada mudança vai
 * direto para o rascunho aberto no editor e entra no desfazer dele.
 */
export function DefinitionsDialog({
  onClose,
  ...props
}: Readonly<DefinitionsDialogProps>) {
  const titleId = useId();
  const [tab, setTab] = useState(ITEMS_TAB);
  const { editor, readOnly } = props;
  return (
    <CModal
      visible
      size="lg"
      scrollable
      aria-labelledby={titleId}
      onClose={onClose}
    >
      <CModalHeader>
        <CModalTitle id={titleId}>Definições do processo</CModalTitle>
      </CModalHeader>
      <CModalBody tabIndex={-1}>
        {readOnly ? (
          <div className="alert alert-info small py-2">
            Você só pode ler este processo: as definições aparecem sem edição.
          </div>
        ) : (
          <div className="d-flex justify-content-end">
            <HistoryActions
              canUndo={editor.canUndo}
              canRedo={editor.canRedo}
              onUndo={editor.undo}
              onRedo={editor.redo}
            />
          </div>
        )}
        <CTabs activeItemKey={tab} onChange={(key) => setTab(String(key))}>
          <CTabList variant="underline">
            <CTab itemKey={ITEMS_TAB}>Itens de dados</CTab>
            <CTab itemKey={ERRORS_TAB}>Erros</CTab>
          </CTabList>
          <CTabContent>
            <CTabPanel className="pt-3" itemKey={ITEMS_TAB}>
              {tab === ITEMS_TAB ? <ItemsTab {...props} /> : null}
            </CTabPanel>
            <CTabPanel className="pt-3" itemKey={ERRORS_TAB}>
              {tab === ERRORS_TAB ? <ErrorsTab {...props} /> : null}
            </CTabPanel>
          </CTabContent>
        </CTabs>
      </CModalBody>
      <CModalFooter>
        {readOnly ? null : (
          <span className="small text-body-secondary me-auto">
            As mudanças ficam no rascunho aberto. Salve o rascunho no editor
            para gravá-las.
          </span>
        )}
        <CButton color="secondary" type="button" onClick={onClose}>
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
