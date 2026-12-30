import { cilArrowBottom, cilArrowTop, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useId } from 'react';

import { stepFieldName } from '@/shared/process/field-keys';
import { type StepField, SUBFIELD_TYPES } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';

import type { ProcessIssue } from '../model/issues';
import { FIELD_TYPE_OPTIONS, type StepFieldPatch } from '../model/step-fields';
import type { SubfieldProblems } from '../model/validation-step-fields';
import { ItemTypeSelect } from '../properties/item-type-select';
import { CheckSettings } from './check-settings';
import { KeySetting, NameSetting } from './field-identity-settings';
import { OptionsSetting, TypeSetting } from './field-type-settings';
import { FileSettings } from './file-settings';
import {
  type FieldRuleChange,
  VisibilitySettings,
} from './visibility-settings';

const UNSUPPORTED_TYPE = 'O grupo não aceita este tipo. Escolha outro.';

/** Os tipos que o subcampo aceita, mais o que ele já tem, para aparecer e ser trocado. */
function typeOptions(current: StepField['type']) {
  const accepted: readonly string[] = SUBFIELD_TYPES;
  return FIELD_TYPE_OPTIONS.filter(
    ({ value }) => accepted.includes(value) || value === current,
  );
}

export type Direction = 'up' | 'down';

interface SubfieldItemProps {
  readonly nodeId: string;
  readonly problems: SubfieldProblems;
  readonly currentKey: string;
  readonly count: number;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly rowId: string;
  readonly buttonId: (direction: Direction) => string;
  readonly onChange: (patch: StepFieldPatch) => void;
  readonly onMove: (direction: Direction) => void;
  readonly onRemove: () => void;
  /** Todos os subcampos do grupo: a regra cita os anteriores. */
  readonly siblings: readonly StepField[];
  /** Outros campos da etapa que já têm conferência. */
  readonly otherChecks: number;
  readonly onRuleChange: (change: FieldRuleChange) => void;
}

interface SubfieldActionsProps
  extends Pick<
    SubfieldItemProps,
    'count' | 'buttonId' | 'onMove' | 'onRemove'
  > {
  readonly name: string;
  readonly position: number;
}

function SubfieldActions({
  name,
  position,
  count,
  buttonId,
  onMove,
  onRemove,
}: Readonly<SubfieldActionsProps>) {
  return (
    <div className="d-flex justify-content-end gap-1">
      <CButton
        id={buttonId('up')}
        variant="ghost"
        size="sm"
        aria-label={`Subir o subcampo ${name}`}
        disabled={position === 1}
        onClick={() => onMove('up')}
      >
        <CIcon icon={cilArrowTop} aria-hidden="true" />
      </CButton>
      <CButton
        id={buttonId('down')}
        variant="ghost"
        size="sm"
        aria-label={`Descer o subcampo ${name}`}
        disabled={position === count}
        onClick={() => onMove('down')}
      >
        <CIcon icon={cilArrowBottom} aria-hidden="true" />
      </CButton>
      <CButton
        color="danger"
        variant="ghost"
        size="sm"
        aria-label={`Remover o subcampo ${name}`}
        onClick={onRemove}
      >
        <CIcon icon={cilTrash} aria-hidden="true" />
      </CButton>
    </div>
  );
}

/** O que o tipo do subcampo pede além do nome: itens da lista, regras do arquivo ou conferência. */
function TypeSettings(props: Readonly<SubfieldItemProps>) {
  const { nodeId, problems, issues, onChange } = props;
  const { field, position } = problems;
  const name = stepFieldName({ field, position });
  const setting = {
    nodeId,
    field,
    name,
    issues,
    onChange,
    subject: 'subcampo' as const,
  };
  if (field.type === 'list') {
    return <ItemTypeSelect {...setting} />;
  }
  if (field.type === 'file') {
    return (
      <FileSettings
        {...setting}
        lacksTypes={problems.lacksFileTypes}
        badSize={problems.badFileSize}
      />
    );
  }
  if (field.type !== 'text') {
    return null;
  }
  return (
    <CheckSettings
      {...setting}
      problems={problems.check}
      others={props.otherChecks}
      inRows
    />
  );
}

export function SubfieldItem(props: Readonly<SubfieldItemProps>) {
  const { nodeId, problems, issues, onChange, readOnly } = props;
  const requiredId = useId();
  const { field, position } = problems;
  const name = stepFieldName({ field, position });
  const setting = {
    nodeId,
    field,
    name,
    issues,
    onChange,
    subject: 'subcampo' as const,
  };
  return (
    <li id={props.rowId} tabIndex={-1} className="border rounded p-2">
      <div className="d-grid gap-2">
        <div>
          <NameSetting
            review={{ ...problems, needsReview: false }}
            subject="subcampo"
            onChange={onChange}
          />
        </div>
        <div>
          <TypeSetting
            {...setting}
            options={typeOptions(field.type)}
            message={problems.unsupported ? UNSUPPORTED_TYPE : undefined}
          />
        </div>
        {field.type === 'choice' ? (
          <div>
            <OptionsSetting {...setting} lacksOptions={problems.lacksOptions} />
          </div>
        ) : null}
        <div>
          <TypeSettings {...props} />
        </div>
        <CheckField
          id={requiredId}
          label="Obrigatório"
          accessibleName={`Subcampo ${name} obrigatório`}
          checked={field.required}
          onChange={(required) => onChange({ required })}
        />
        <VisibilitySettings
          key={field.id}
          {...setting}
          fields={props.siblings}
          onRuleChange={props.onRuleChange}
          row
        />
        <div>
          <KeySetting {...setting} currentKey={props.currentKey} />
        </div>
        {readOnly ? null : (
          <SubfieldActions
            name={name}
            position={position}
            count={props.count}
            buttonId={props.buttonId}
            onMove={props.onMove}
            onRemove={props.onRemove}
          />
        )}
      </div>
    </li>
  );
}
