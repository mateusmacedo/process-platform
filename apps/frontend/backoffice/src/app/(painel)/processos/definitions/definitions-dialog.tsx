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
import type { EventDefinitionType } from '../model/declarations';
import { DECLARATION_TEXTS } from './declaration-texts';
import { DeclarationsTab } from './declarations-tab';
import type { DefinitionsTabProps } from './definitions-types';
import { ItemsTab } from './items-tab';

const ITEMS_TAB = 'items';

/** A ordem das abas é a do desenho: sinais, erros e escalações. */
const DECLARATION_TABS: readonly EventDefinitionType[] = [
  'signal',
  'error',
  'escalation',
];

export interface DefinitionsDialogProps extends DefinitionsTabProps {
  readonly onClose: () => void;
}

/**
 * As definições do processo principal: itens de dados, sinais, erros, escalações e definições de evento reutilizáveis. Cada mudança vai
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
            {DECLARATION_TABS.map((type) => (
              <CTab key={type} itemKey={type}>
                {DECLARATION_TEXTS[type].tabLabel}
              </CTab>
            ))}
          </CTabList>
          <CTabContent>
            <CTabPanel className="pt-3" itemKey={ITEMS_TAB}>
              {tab === ITEMS_TAB ? <ItemsTab {...props} /> : null}
            </CTabPanel>
            {DECLARATION_TABS.map((type) => (
              <CTabPanel key={type} className="pt-3" itemKey={type}>
                {tab === type ? (
                  <DeclarationsTab {...props} type={type} />
                ) : null}
              </CTabPanel>
            ))}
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
