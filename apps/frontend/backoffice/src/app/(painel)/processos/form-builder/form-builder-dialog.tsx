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
import { blockName, kindOf } from '../model/block-specs';
import type { ProcessIssue } from '../model/issues';
import { isRepeated } from '../model/repeated-steps';
import type { ProcessNode } from '../process-graph';
import { FormAssembly } from './form-assembly';
import { FormPreview } from './form-preview';
import { type FormBuilderEditor, useFormBuilder } from './use-form-builder';

const ASSEMBLY_TAB = 'assembly';
const PREVIEW_TAB = 'preview';

export interface FormBuilderDialogProps {
  readonly node: ProcessNode;
  /** Problemas do bloco; os de cada campo aparecem junto dele. */
  readonly issues: readonly ProcessIssue[];
  readonly editor: FormBuilderEditor;
  /** Quem só pode ler o processo vê os campos e a prévia, sem nada que altere. */
  readonly readOnly: boolean;
  readonly onClose: () => void;
}

/**
 * Construtor do formulário de uma etapa: a montagem, com os tipos de campo, a lista e as propriedades, e a prévia do que
 * a pessoa vai preencher. Cada mudança vai direto para o rascunho aberto no editor e entra no desfazer dele.
 */
export function FormBuilderDialog({
  node,
  issues,
  editor,
  readOnly,
  onClose,
}: Readonly<FormBuilderDialogProps>) {
  const titleId = useId();
  const [tab, setTab] = useState(ASSEMBLY_TAB);
  const builder = useFormBuilder({ node, editor });
  return (
    <CModal
      visible
      fullscreen
      scrollable
      aria-labelledby={titleId}
      onClose={onClose}
    >
      <CModalHeader>
        <CModalTitle
          id={titleId}
        >{`Formulário de "${blockName(node)}"`}</CModalTitle>
      </CModalHeader>
      <CModalBody id={builder.bodyId} className="form-builder" tabIndex={-1}>
        {readOnly ? (
          <div className="alert alert-info small py-2">
            Você só pode ler este processo: o formulário aparece sem edição.
          </div>
        ) : (
          <div className="form-builder__history">
            <HistoryActions
              canUndo={editor.canUndo}
              canRedo={editor.canRedo}
              onUndo={builder.undo}
              onRedo={builder.redo}
            />
          </div>
        )}
        <CTabs activeItemKey={tab} onChange={(key) => setTab(String(key))}>
          <CTabList variant="underline">
            <CTab itemKey={ASSEMBLY_TAB}>Montagem</CTab>
            <CTab itemKey={PREVIEW_TAB}>Prévia</CTab>
          </CTabList>
          <CTabContent>
            <CTabPanel className="pt-3" itemKey={ASSEMBLY_TAB}>
              {tab === ASSEMBLY_TAB ? (
                <FormAssembly
                  node={node}
                  issues={issues}
                  builder={builder}
                  readOnly={readOnly}
                  onChangeField={editor.updateStepField}
                  createId={editor.createFieldId}
                />
              ) : null}
            </CTabPanel>
            <CTabPanel className="pt-3" itemKey={PREVIEW_TAB}>
              {tab === PREVIEW_TAB ? (
                <FormPreview
                  kind={kindOf(node)}
                  repeated={isRepeated(node)}
                  fields={builder.fields}
                />
              ) : null}
            </CTabPanel>
          </CTabContent>
        </CTabs>
        <output className="visually-hidden">
          <span key={builder.announcement.turn}>
            {builder.announcement.text}
          </span>
        </output>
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
