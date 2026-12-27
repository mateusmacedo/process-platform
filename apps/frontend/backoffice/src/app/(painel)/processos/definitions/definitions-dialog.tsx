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

import type { ContractReader } from '@/shared/api/contract-reading-contract';

import { HistoryActions } from '../editor-toolbar';
import type { EventDefinitionType } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { CollaborationTab } from './collaboration-tab';
import { ContractImportDialog } from './contract-import/contract-import-dialog';
import { useImportDialog } from './contract-import/use-import-dialog';
import { CorrelationTab } from './correlation-tab';
import { DECLARATION_TEXTS } from './declaration-texts';
import { DeclarationsTab } from './declarations-tab';
import {
  COLLABORATION_TAB,
  CORRELATION_TAB,
  INTERFACES_TAB,
  ITEMS_TAB,
  openingTab,
} from './definitions-opening';
import type { DefinitionsTabProps } from './definitions-types';
import { InterfacesTab } from './interfaces-tab';
import { ItemsTab } from './items-tab';

/** A ordem das abas é a do desenho: mensagens, sinais, erros e escalações. */
const DECLARATION_TABS: readonly EventDefinitionType[] = [
  'message',
  'signal',
  'error',
  'escalation',
];

export interface DefinitionsDialogProps extends DefinitionsTabProps {
  readonly onClose: () => void;
  /** O problema que a pessoa escolheu ver: a janela abre na aba dele. */
  readonly issue?: ProcessIssue;
  /** O nome do processo aberto, para o participante que é ele mesmo. */
  readonly processName?: string;
  /** Lê o arquivo de um contrato; sem ele, a importação não é oferecida. */
  readonly contractReader?: ContractReader;
}

/**
 * As definições do processo principal: itens de dados, mensagens, sinais, erros, escalações e definições de evento
 * reutilizáveis. Cada mudança vai direto para o rascunho aberto no editor e entra no desfazer dele.
 * A aba Correlação traz as propriedades e as chaves que dizem a qual execução cada mensagem vai.
 * A aba Serviços traz as interfaces com as operações que os blocos escolhem.
 */
export function DefinitionsDialog({
  onClose,
  contractReader,
  ...props
}: Readonly<DefinitionsDialogProps>) {
  const dialog = useImportDialog();
  const titleId = useId();
  const [tab, setTab] = useState(() => openingTab(props));
  const { editor, readOnly } = props;
  return (
    <>
      <CModal
        visible
        focus={dialog.importing === null}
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
              <CTab itemKey={CORRELATION_TAB}>Correlação</CTab>
              <CTab itemKey={INTERFACES_TAB}>Serviços</CTab>
              <CTab itemKey={COLLABORATION_TAB}>Colaboração</CTab>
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
              <CTabPanel className="pt-3" itemKey={CORRELATION_TAB}>
                {tab === CORRELATION_TAB ? <CorrelationTab {...props} /> : null}
              </CTabPanel>
              <CTabPanel className="pt-3" itemKey={INTERFACES_TAB}>
                {tab === INTERFACES_TAB ? (
                  <InterfacesTab
                    {...props}
                    onImport={contractReader && dialog.open}
                  />
                ) : null}
              </CTabPanel>
              <CTabPanel className="pt-3" itemKey={COLLABORATION_TAB}>
                {tab === COLLABORATION_TAB ? (
                  <CollaborationTab {...props} />
                ) : null}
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
      {dialog.importing && contractReader ? (
        <ContractImportDialog
          reader={contractReader}
          declarations={props.declarations}
          editor={editor}
          contractId={dialog.importing.contractId}
          onClose={dialog.close}
        />
      ) : null}
    </>
  );
}
