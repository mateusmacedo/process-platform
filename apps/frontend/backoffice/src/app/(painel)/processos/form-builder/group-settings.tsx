import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';
import { flushSync } from 'react-dom';

import { useAnnouncement } from '@/shared/hooks/use-announcement';
import { stepFieldName, subfieldKeys } from '@/shared/process/field-keys';
import { MAX_GROUP_FIELDS, type StepField } from '@/shared/process/fields';

import {
  addSubfield,
  asSubfield,
  moveSubfield,
  patchSubfield,
  removeSubfield,
} from '../model/group-fields';
import type { ProcessIssue } from '../model/issues';
import { stepFieldIssues } from '../model/step-field-review';
import { DEFAULT_FILE_RULES, type StepFieldPatch } from '../model/step-fields';
import type {
  GroupProblems,
  GroupSizeProblem,
  SubfieldProblems,
} from '../model/validation-step-fields';
import { type Direction, SubfieldItem } from './group-subfield';
import { focusFirst } from './use-focus-recovery';
import type { FieldRuleChange } from './visibility-settings';

const SIZE_PROBLEM_TEXT: Readonly<Record<GroupSizeProblem, string>> = {
  empty: 'Acrescente ao menos um subcampo.',
  'too-many': `O grupo aceita até ${MAX_GROUP_FIELDS} subcampos. Remova os que sobram.`,
};

const CEILING_REASON = `O grupo já tem ${MAX_GROUP_FIELDS} subcampos, o máximo.`;

/** Como a mudança entra no histórico: um passo só dela ou junto da digitação seguida no mesmo lugar. */
export interface GroupChangeMerge {
  readonly discrete?: boolean;
  readonly mergeKey?: string;
}

/** Códigos que outro controle do grupo ou do subcampo já mostra. */
const SHOWN_ELSEWHERE: ReadonlySet<string> = new Set([
  'field-key-format',
  'field-key-reserved',
  'field-key-repeated',
  'field-visibility',
  'choice-option',
  'for-each-list-field',
  'group-without-fields',
  'too-many-group-fields',
  'unnamed-subfield',
  'duplicate-subfield',
  'subfield-without-options',
  'invalid-subfield-type',
  'invalid-file-types',
  'invalid-file-size',
]);

interface GroupIssuesParams {
  readonly issues: readonly ProcessIssue[];
  readonly nodeId: string;
  readonly field: StepField;
}

/** O que o servidor aponta no grupo ou nos subcampos e nenhum outro controle mostra. */
function unshownIssues(params: GroupIssuesParams): readonly ProcessIssue[] {
  return stepFieldIssues(params).filter(
    ({ key }) => !SHOWN_ELSEWHERE.has(key.slice(0, key.indexOf(':'))),
  );
}

const OWN_STEP: GroupChangeMerge = { discrete: true };

/** O que o tipo novo do subcampo pede para já valer, como no campo do topo. */
function typeDefaults(type: StepFieldPatch['type']): StepFieldPatch {
  if (type === 'list') {
    return { itemType: 'text' };
  }
  return type === 'file' ? { file: DEFAULT_FILE_RULES } : {};
}

export interface GroupSettingsProps {
  /** Quantos campos da etapa, do topo e de linha, já têm conferência. */
  readonly checks: number;
  readonly nodeId: string;
  readonly field: StepField;
  /** Nome do grupo, para o leitor de tela. */
  readonly name: string;
  readonly problems: GroupProblems;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly createId: () => string;
  readonly onChange: (patch: StepFieldPatch, merge: GroupChangeMerge) => void;
}

/** Os subcampos de um grupo: acrescentar, editar, mudar a ordem pelos botões e remover (ADR 0041). */
export function GroupSettings({
  nodeId,
  field,
  name,
  problems,
  issues,
  readOnly,
  createId,
  onChange,
  checks,
}: Readonly<GroupSettingsProps>) {
  const baseId = useId();
  const headingId = `${baseId}-heading`;
  const reasonId = `${baseId}-reason`;
  const addId = `${baseId}-add`;
  const { announcement, announce } = useAnnouncement();
  const fields = field.fields ?? [];
  const keys = subfieldKeys(fields);
  const full = fields.length >= MAX_GROUP_FIELDS;
  const rowId = (id: string) => `${baseId}-row-${id}`;
  const buttonId = (id: string, direction: Direction) =>
    `${baseId}-${direction}-${id}`;

  function commit(next: readonly StepField[], merge: GroupChangeMerge) {
    onChange({ fields: next }, merge);
  }

  function add() {
    const id = createId();
    flushSync(() => commit(addSubfield({ fields, id }), OWN_STEP));
    announce(`Subcampo incluído na posição ${fields.length + 1}.`);
    focusFirst([rowId(id)]);
  }

  function patch(id: string, changed: StepFieldPatch) {
    const mergeKey = `${id}:${Object.keys(changed).join(',')}`;
    const next = { ...typeDefaults(changed.type), ...changed };
    commit(patchSubfield({ fields, id, patch: next }), { mergeKey });
  }

  function changeRule(id: string, change: FieldRuleChange) {
    const { visibleWhen, pinned, discrete } = change;
    const next = fields.map((one) => {
      if (one.id === id) {
        return asSubfield({ ...one, visibleWhen });
      }
      return one.id === pinned?.fieldId ? { ...one, key: pinned.key } : one;
    });
    commit(next, discrete ? OWN_STEP : { mergeKey: `${id}:visibleWhen` });
  }

  function move(subfield: SubfieldProblems, direction: Direction) {
    const { id } = subfield.field;
    const toIndex = subfield.position + (direction === 'up' ? -2 : 0);
    flushSync(() => commit(moveSubfield({ fields, id, toIndex }), OWN_STEP));
    announce(
      `${stepFieldName(subfield)} foi para a posição ${toIndex + 1} de ${fields.length}.`,
    );
    const opposite = direction === 'up' ? 'down' : 'up';
    focusFirst([buttonId(id, direction), buttonId(id, opposite)]);
  }

  function remove(subfield: SubfieldProblems) {
    const { id } = subfield.field;
    const index = subfield.position - 1;
    const neighbor = fields[index + 1] ?? fields[index - 1];
    flushSync(() => commit(removeSubfield({ fields, id }), OWN_STEP));
    announce(`Subcampo removido: ${stepFieldName(subfield)}.`);
    focusFirst([neighbor === undefined ? addId : rowId(neighbor.id)]);
  }

  return (
    <section aria-labelledby={headingId} className="d-grid gap-2">
      <h4 id={headingId} className="h6 mb-0">
        Subcampos de {name}
      </h4>
      <p className="small text-body-secondary mb-0">
        Cada linha do grupo tem estes campos.
      </p>
      {problems.size === null ? null : (
        <p className="small text-danger mb-0">
          {SIZE_PROBLEM_TEXT[problems.size]}
        </p>
      )}
      {unshownIssues({ issues, nodeId, field }).map((issue) => (
        <p key={issue.key} className="small text-danger mb-0">
          {issue.message}
        </p>
      ))}
      <ol className="list-unstyled d-grid gap-2 mb-0">
        {problems.subfields.map((subfield) => (
          <SubfieldItem
            key={subfield.field.id}
            nodeId={nodeId}
            problems={subfield}
            currentKey={keys.get(subfield.field.id) ?? ''}
            count={fields.length}
            issues={issues}
            readOnly={readOnly}
            rowId={rowId(subfield.field.id)}
            buttonId={(direction) => buttonId(subfield.field.id, direction)}
            onChange={(changed) => patch(subfield.field.id, changed)}
            siblings={fields}
            otherChecks={checks - (subfield.field.check ? 1 : 0)}
            onRuleChange={(change) => changeRule(subfield.field.id, change)}
            onMove={(direction) => move(subfield, direction)}
            onRemove={() => remove(subfield)}
          />
        ))}
      </ol>
      {readOnly ? null : (
        <div>
          <CButton
            id={addId}
            color="secondary"
            variant="outline"
            size="sm"
            disabled={full}
            aria-describedby={full ? reasonId : undefined}
            onClick={add}
          >
            <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
            Acrescentar subcampo
          </CButton>
          {full ? (
            <p id={reasonId} className="small text-body-secondary mt-1 mb-0">
              {CEILING_REASON}
            </p>
          ) : null}
        </div>
      )}
      <div className="visually-hidden" aria-live="polite">
        <span key={announcement.turn}>{announcement.text}</span>
      </div>
    </section>
  );
}
