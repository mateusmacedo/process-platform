import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { ItemProperty, PropertyType } from '../model/declarations';
import { CommittedField } from './committed-field';

const TYPE_LABEL: Readonly<Record<PropertyType, string>> = {
  text: 'Texto',
  date: 'Data',
  choice: 'Opção de uma lista',
  number: 'Número',
  boolean: 'Sim ou não',
};

const TYPES = Object.keys(TYPE_LABEL) as readonly PropertyType[];

/** O nome de campo que o `process` aceita. */
const PROPERTY_NAME = /^[A-Za-z0-9_]{1,40}$/;

/** O tamanho máximo do título que o `process` aceita. */
const TITLE_LIMIT = 80;

/** A lista de opções escrita uma por linha, sem vazias nem repetidas. */
function optionsOfText(text: string): string[] {
  const options = text
    .split('\n')
    .map((option) => option.trim())
    .filter((option) => option !== '');
  return [...new Set(options)];
}

interface RetypedParams {
  readonly property: ItemProperty;
  readonly type: PropertyType;
}

// WHY: o `process` recusa o documento com um campo de opção sem nenhuma opção; o tipo novo já nasce com uma.
function retyped({ property, type }: RetypedParams): ItemProperty {
  const options = type === 'choice' ? ['Opção 1'] : [];
  return { ...property, type, options, defaultValue: undefined };
}

export interface PropertyChange {
  readonly property: ItemProperty;
  /** O campo que está sendo digitado, para o desfazer juntar a digitação. */
  readonly typing?: string;
}

export interface PropertyFieldsProps {
  readonly property: ItemProperty;
  /** Os nomes dos outros campos da estrutura, que este não pode repetir. */
  readonly names: ReadonlySet<string>;
  readonly readOnly: boolean;
  readonly onChange: (change: PropertyChange) => void;
  readonly onRemove: () => void;
}

interface PropertyTypeFieldsProps {
  readonly property: ItemProperty;
  readonly readOnly: boolean;
  readonly onChange: (change: PropertyChange) => void;
}

/** O tipo do campo e, na lista de opções, as opções dela. */
function PropertyTypeFields({
  property,
  readOnly,
  onChange,
}: Readonly<PropertyTypeFieldsProps>) {
  const typeId = useId();

  function writeOptions(text: string): string | undefined {
    const options = optionsOfText(text);
    if (options.length === 0) {
      return 'Informe ao menos uma opção.';
    }
    onChange({ property: { ...property, options } });
    return undefined;
  }

  return (
    <>
      <CFormSelect
        id={typeId}
        label="Tipo"
        size="sm"
        className="mb-2"
        disabled={readOnly}
        value={property.type}
        onChange={(event) => {
          const type = TYPES.find((known) => known === event.target.value);
          if (type !== undefined) {
            onChange({ property: retyped({ property, type }) });
          }
        }}
      >
        {TYPES.map((type) => (
          <option key={type} value={type}>
            {TYPE_LABEL[type]}
          </option>
        ))}
      </CFormSelect>
      {property.type === 'choice' ? (
        <CommittedField
          label="Opções (uma por linha)"
          rows={3}
          value={property.options.join('\n')}
          disabled={readOnly}
          onCommit={writeOptions}
        />
      ) : null}
    </>
  );
}

/** Um campo da estrutura: nome, título, tipo, opções e se é obrigatório. */
export function PropertyFields({
  property,
  names,
  readOnly,
  onChange,
  onRemove,
}: Readonly<PropertyFieldsProps>) {
  const titleId = useId();
  const requiredId = useId();
  const change = (patch: Partial<ItemProperty>, typing?: string) =>
    onChange({ property: { ...property, ...patch }, typing });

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
    <li
      className="border rounded p-2"
      aria-label={`Campo ${property.name || 'sem nome'}`}
    >
      <CommittedField
        label="Nome do campo"
        value={property.name}
        disabled={readOnly}
        onCommit={rename}
      />
      <CFormInput
        id={titleId}
        label="Título"
        size="sm"
        className="mb-2"
        maxLength={TITLE_LIMIT}
        disabled={readOnly}
        value={property.title}
        onChange={(event) => change({ title: event.target.value }, 'title')}
      />
      <PropertyTypeFields
        property={property}
        readOnly={readOnly}
        onChange={onChange}
      />
      <div className="d-flex align-items-center justify-content-between gap-2">
        <CheckField
          id={requiredId}
          label="Obrigatório"
          disabled={readOnly}
          checked={property.required}
          onChange={(required) => change({ required })}
        />
        {readOnly ? null : (
          <CButton
            color="danger"
            variant="ghost"
            size="sm"
            aria-label={`Remover o campo ${property.name}`}
            onClick={onRemove}
          >
            <CIcon icon={cilTrash} aria-hidden="true" />
          </CButton>
        )}
      </div>
    </li>
  );
}
