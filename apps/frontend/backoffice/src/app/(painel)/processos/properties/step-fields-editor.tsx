import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { isDataKey } from '@/shared/process/data-keys';
import { fieldKeys, stepFieldName } from '@/shared/process/field-keys';
import { CheckField } from '@/shared/ui/check-field';
import { kindOf } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
import { fieldLabel } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import { fieldTypeOptions, type StepFieldPatch } from '../model/step-fields';
import {
  type FieldNameProblem,
  type StepFieldProblems,
  stepFieldProblems,
} from '../model/validation-step-fields';
import type { ProcessNode } from '../process-graph';
import { KEY_FORMAT_HELP } from './data-fields';
import { ExpressionInput, itemIssue } from './expression-input';
import { fieldRuleIssue, ItemTypeSelect } from './item-type-select';
import type { StepFieldCommands } from './panel-commands';

const NAME_PROBLEM_TEXT: Readonly<Record<FieldNameProblem, string>> = {
  blank: 'Dê um nome ao campo.',
  repeated: 'Já existe um campo com este nome.',
};

/** Cada linha do texto é uma opção; as linhas em branco ficam enquanto se digita e saem quando o roteiro é montado. */
const OPTION_SEPARATOR = '\n';

/** Códigos dos problemas da chave de um campo, na ordem em que a linha os mostra. */
const KEY_ISSUE_CODES: readonly string[] = [
  'field-key-format',
  'field-key-reserved',
  'field-key-repeated',
];

/** O campo de lista no resultado do "para cada", que a validação do `process` recusa. */
const LIST_IN_FOR_EACH = 'for-each-list-field';

interface StepFieldRowProps {
  readonly nodeId: string;
  readonly kind: BlockKind;
  readonly problems: StepFieldProblems;
  /** Chave pela qual as expressões leem o campo: a escrita ou a sugerida pelo nome. */
  readonly currentKey: string;
  readonly issues: readonly ProcessIssue[];
  readonly commands: StepFieldCommands;
}

function StepFieldRow({
  nodeId,
  kind,
  problems,
  currentKey,
  issues,
  commands,
}: Readonly<StepFieldRowProps>) {
  const requiredId = useId();
  const { field, position } = problems;
  const name = stepFieldName({ field, position });
  const writtenKey = field.key ?? '';
  const keyIssue = itemIssue({
    issues,
    codes: KEY_ISSUE_CODES,
    nodeId,
    itemId: field.id,
  });
  const badFormat = writtenKey.trim() !== '' && !isDataKey(writtenKey.trim());
  const initialIssue = itemIssue({
    issues,
    codes: ['field-initial'],
    nodeId,
    itemId: field.id,
  });
  const typeIssue = fieldRuleIssue({
    issues,
    code: LIST_IN_FOR_EACH,
    nodeId,
    fieldId: field.id,
  });
  const typeOptions = fieldTypeOptions({ kind, current: field.type });
  const nameProblem =
    problems.name === null ? undefined : NAME_PROBLEM_TEXT[problems.name];
  const update = (patch: StepFieldPatch) =>
    commands.updateStepField({ nodeId, fieldId: field.id, patch });
  return (
    <li>
      <div className="d-flex gap-2">
        <CFormInput
          size="sm"
          aria-label={`Nome do campo ${position}`}
          invalid={nameProblem !== undefined}
          feedbackInvalid={nameProblem}
          value={field.label}
          onChange={(event) => update({ label: event.target.value })}
        />
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o campo ${name}`}
          onClick={() =>
            commands.removeStepField({ nodeId, fieldId: field.id })
          }
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      </div>
      <CFormSelect
        size="sm"
        className="mt-1"
        aria-label={`Tipo do campo ${name}`}
        invalid={typeIssue !== undefined}
        feedbackInvalid={typeIssue?.message}
        value={field.type}
        onChange={(event) => {
          const chosen = typeOptions.find(
            (option) => option.value === event.target.value,
          );
          if (chosen) {
            update({ type: chosen.value });
          }
        }}
      >
        {typeOptions.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </CFormSelect>
      {field.type === 'choice' ? (
        <CFormTextarea
          className="form-control-sm mt-1"
          rows={3}
          aria-label={`Opções do campo ${name}`}
          placeholder="Uma opção por linha"
          invalid={problems.lacksOptions}
          feedbackInvalid={
            problems.lacksOptions ? 'Escreva ao menos uma opção.' : undefined
          }
          value={(field.options ?? []).join(OPTION_SEPARATOR)}
          onChange={(event) =>
            update({ options: event.target.value.split(OPTION_SEPARATOR) })
          }
        />
      ) : null}
      {field.type === 'list' ? (
        <ItemTypeSelect
          name={name}
          nodeId={nodeId}
          field={field}
          issues={issues}
          onChange={update}
        />
      ) : null}
      <CheckField
        id={requiredId}
        className="mt-1"
        label="Obrigatório"
        accessibleName={`Campo ${name} obrigatório`}
        checked={field.required}
        onChange={(required) => update({ required })}
      />
      <CFormInput
        size="sm"
        className="font-monospace mt-1"
        aria-label={`Chave do campo ${name}`}
        placeholder={currentKey}
        spellCheck={false}
        autoCapitalize="none"
        invalid={keyIssue !== undefined}
        feedbackInvalid={badFormat ? KEY_FORMAT_HELP : keyIssue?.message}
        value={writtenKey}
        onChange={(event) => update({ key: event.target.value })}
      />
      <ExpressionInput
        name={`Valor inicial do campo ${name}`}
        placeholder="Valor inicial, por exemplo: etapas.<bloco>.<dado>"
        value={field.initial ?? ''}
        issue={initialIssue}
        onChange={(initial) => update({ initial })}
      />
    </li>
  );
}

export interface StepFieldsEditorProps {
  readonly node: ProcessNode;
  /** Problemas do bloco; os da chave e do valor inicial de cada campo aparecem junto do campo. */
  readonly issues?: readonly ProcessIssue[];
  readonly commands: StepFieldCommands;
}

/**
 * Campos que a pessoa preenche ao resolver a etapa: nome, tipo, obrigatoriedade, opções da lista, o tipo dos itens da
 * lista de valores, a chave pela qual as expressões leem o valor e a expressão do valor inicial, além de criar e
 * remover.
 */
export function StepFieldsEditor({
  node,
  issues = [],
  commands,
}: Readonly<StepFieldsEditorProps>) {
  const fields = node.data.fields ?? [];
  const problems = stepFieldProblems(fields);
  const keys = fieldKeys(fields);
  const legend = fieldLabel({ kind: kindOf(node), field: 'fields' });
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{legend}</legend>
      {problems.length === 0 ? (
        <p className="small text-body-secondary mb-2">
          Nenhum campo: a etapa é resolvida sem preencher nada.
        </p>
      ) : (
        <ul className="list-unstyled d-grid gap-3 mb-2">
          {problems.map((item) => (
            <StepFieldRow
              key={item.field.id}
              nodeId={node.id}
              kind={kindOf(node)}
              problems={item}
              currentKey={keys.get(item.field.id) ?? ''}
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
        onClick={() => commands.addStepField(node.id)}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar campo
      </CButton>
    </fieldset>
  );
}
