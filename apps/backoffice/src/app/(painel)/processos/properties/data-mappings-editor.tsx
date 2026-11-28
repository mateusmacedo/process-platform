import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';

import type { DataMapping } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import type { MappingList } from '../model/data-mappings';
import type { ProcessIssue } from '../model/issues';
import type { ProcessNode } from '../process-graph';
import { ExpressionInput, itemIssue } from './expression-input';
import type { MappingCommands } from './panel-commands';

interface ListText {
  /** "entrada" ou "saída", para os rótulos de cada linha. */
  readonly noun: string;
  readonly empty: string;
  readonly add: string;
  /** Códigos dos problemas da lista, na ordem em que a linha os mostra. */
  readonly codes: readonly string[];
  readonly placeholder: string;
}

const LIST_TEXT: Readonly<Record<MappingList, ListText>> = {
  dataInputs: {
    noun: 'entrada',
    empty: 'Nenhuma entrada: o subprocesso começa sem receber dados.',
    add: 'Adicionar entrada',
    codes: [
      'data-input-key',
      'data-input-repeated',
      'data-input-blank',
      'data-input-expression',
    ],
    placeholder: 'etapas.<bloco>.<dado>',
  },
  dataOutputs: {
    noun: 'saída',
    empty: 'Nenhuma saída: os blocos seguintes não leem nada do subprocesso.',
    add: 'Adicionar saída',
    codes: [
      'data-output-key',
      'data-output-repeated',
      'data-output-blank',
      'data-output-expression',
    ],
    placeholder: 'etapas.<bloco de dentro>.<dado>',
  },
};

interface MappingRowProps {
  readonly nodeId: string;
  readonly list: MappingList;
  readonly mapping: DataMapping;
  readonly position: number;
  readonly issues: readonly ProcessIssue[];
  readonly commands: MappingCommands;
}

function MappingRow({
  nodeId,
  list,
  mapping,
  position,
  issues,
  commands,
}: Readonly<MappingRowProps>) {
  const text = LIST_TEXT[list];
  const name = mapping.key.trim() || `${text.noun} ${position}`;
  const issue = itemIssue({
    issues,
    codes: text.codes,
    nodeId,
    itemId: mapping.id,
  });
  const update = (patch: Partial<Omit<DataMapping, 'id'>>) =>
    commands.updateMapping({ nodeId, list, mappingId: mapping.id, patch });
  return (
    <li>
      <div className="d-flex gap-2">
        <CFormInput
          size="sm"
          className="font-monospace"
          aria-label={`Chave da ${text.noun} ${position}`}
          placeholder="chave"
          spellCheck={false}
          autoCapitalize="none"
          value={mapping.key}
          onChange={(event) => update({ key: event.target.value })}
        />
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover a ${text.noun} ${name}`}
          onClick={() =>
            commands.removeMapping({ nodeId, list, mappingId: mapping.id })
          }
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      </div>
      <ExpressionInput
        name={`Expressão da ${text.noun} ${name}`}
        placeholder={text.placeholder}
        value={mapping.expression}
        issue={issue}
        onChange={(expression) => update({ expression })}
      />
    </li>
  );
}

export interface DataMappingsEditorProps {
  readonly node: ProcessNode;
  readonly list: MappingList;
  readonly issues: readonly ProcessIssue[];
  readonly commands: MappingCommands;
}

/**
 * Dados que entram no subprocesso ou saem dele: cada um tem uma chave e a expressão que o calcula. A entrada lê os
 * blocos do canvas de fora; a saída lê os blocos do canvas interno e as entradas.
 */
export function DataMappingsEditor({
  node,
  list,
  issues,
  commands,
}: Readonly<DataMappingsEditorProps>) {
  const text = LIST_TEXT[list];
  const mappings = node.data[list] ?? [];
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{FIELD_LABEL[list]}</legend>
      {mappings.length === 0 ? (
        <p className="small text-body-secondary mb-2">{text.empty}</p>
      ) : (
        <ul className="list-unstyled d-grid gap-3 mb-2">
          {mappings.map((mapping, index) => (
            <MappingRow
              key={mapping.id}
              nodeId={node.id}
              list={list}
              mapping={mapping}
              position={index + 1}
              issues={issues}
              commands={commands}
            />
          ))}
        </ul>
      )}
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        onClick={() => commands.addMapping({ nodeId: node.id, list })}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        {text.add}
      </CButton>
    </fieldset>
  );
}
