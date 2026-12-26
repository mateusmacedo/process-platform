import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';
import { type ReactNode, useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { ProcessIssue } from '../model/issues';
import {
  STRUCTURE_LIMITS,
  type StructureField,
} from '../model/structure-fields';
import { IssueList } from '../properties/issue-list';
import { CommittedField } from './committed-field';
import { PropertyTypeFields } from './property-type-fields';
import { shownPath } from './structure-texts';

/** O nome de campo que o `process` aceita. */
const PROPERTY_NAME = /^\w{1,40}$/;

export interface FieldChange {
  readonly field: StructureField;
  /** O campo que está sendo digitado, para o desfazer juntar a digitação. */
  readonly typing?: string;
}

export interface PropertyFieldsProps {
  readonly field: StructureField;
  /** O caminho do campo na estrutura, como `endereco.rua` ou `itens[].preco`. */
  readonly path: string;
  /** O nível do campo; os da raiz são o primeiro. */
  readonly level: number;
  /** Os nomes dos outros campos do mesmo grupo, que este não pode repetir. */
  readonly names: ReadonlySet<string>;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onChange: (change: FieldChange) => void;
  readonly onRemove: () => void;
  /** Os campos de dentro, no grupo e na lista de grupos. */
  readonly children?: ReactNode;
}

interface FieldPatch {
  readonly name?: string;
  readonly title?: string;
  readonly required?: boolean;
}

/** Um campo da estrutura: nome, título, tipo, se é obrigatório, os problemas dele e os campos de dentro. */
export function PropertyFields({
  field,
  path,
  level,
  names,
  issues,
  readOnly,
  onChange,
  onRemove,
  children,
}: Readonly<PropertyFieldsProps>) {
  const titleId = useId();
  const requiredId = useId();
  const shown = shownPath({ field, path });
  const change = (patch: FieldPatch, typing?: string) =>
    onChange({ field: { ...field, ...patch }, typing });

  function rename(name: string): string | undefined {
    const next = name.trim();
    if (!PROPERTY_NAME.test(next)) {
      return 'Use até 40 letras, números ou "_".';
    }
    if (names.has(next)) {
      return 'Outro campo já tem esse nome.';
    }
    change({ name: next });
    return undefined;
  }

  return (
    <li className="border rounded p-2" aria-label={`Campo ${shown}`}>
      <CommittedField
        label="Nome do campo"
        value={field.name}
        disabled={readOnly}
        onCommit={rename}
      />
      <CFormInput
        id={titleId}
        label="Título"
        size="sm"
        className="mb-2"
        maxLength={STRUCTURE_LIMITS.title}
        disabled={readOnly}
        value={field.title}
        onChange={(event) => change({ title: event.target.value }, 'title')}
      />
      <PropertyTypeFields
        field={field}
        path={shown}
        level={level}
        readOnly={readOnly}
        onChange={(changed) => onChange({ field: changed })}
      />
      <div className="d-flex align-items-center justify-content-between gap-2">
        <CheckField
          id={requiredId}
          label="Obrigatório"
          disabled={readOnly}
          checked={field.required}
          onChange={(required) => change({ required })}
        />
        {readOnly ? null : (
          <CButton
            color="danger"
            variant="ghost"
            size="sm"
            aria-label={`Remover o campo ${shown}`}
            onClick={onRemove}
          >
            <CIcon icon={cilTrash} aria-hidden="true" />
          </CButton>
        )}
      </div>
      <IssueList issues={issues} />
      {children}
    </li>
  );
}
