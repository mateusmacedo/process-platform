import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import type { FieldInputValue, StepField } from '@/shared/process/fields';

import {
  type Declarations,
  type EventDeclaration,
  type EventDefinitionType,
  type ItemProperty,
  propertiesOf,
} from './model/declarations';
import { declarationCode, declaredOfType } from './model/event-types';
import { FieldInput } from './simulation-field-input';

/** O que se digita para dizer qual declaração chegou: o código do erro e da escalação, e o nome do sinal. */
function keyOf(
  declaration: EventDeclaration,
  type: EventDefinitionType,
): string | undefined {
  return type === 'signal'
    ? declaration.name
    : declarationCode(declaration, type);
}

export interface EventKeysParams {
  readonly declarations: Declarations;
  readonly type: EventDefinitionType;
}

/** As chaves declaradas do tipo, sem repetir, para a pessoa escolher. */
export function declaredKeys(params: EventKeysParams): readonly string[] {
  const { declarations, type } = params;
  const keys = new Set<string>();
  for (const declaration of declaredOfType(declarations, type)) {
    const key = keyOf(declaration, type);
    if (key) {
      keys.add(key);
    }
  }
  return [...keys];
}

interface PayloadPropertiesParams extends EventKeysParams {
  readonly key: string;
}

/** Os campos da carga da primeira declaração com a chave e uma estrutura. */
function payloadProperties(
  params: PayloadPropertiesParams,
): readonly ItemProperty[] {
  const { declarations, type, key } = params;
  for (const declaration of declaredOfType(declarations, type)) {
    const item = declarations.itemDefinitions.find(
      (candidate) => candidate.id === declaration.structureRef,
    );
    if (keyOf(declaration, type) === key && item !== undefined) {
      return propertiesOf(item);
    }
  }
  return [];
}

function fieldOf(property: ItemProperty): StepField {
  return {
    id: property.name,
    label: property.title || property.name,
    type: property.type === 'boolean' ? 'checkbox' : property.type,
    required: property.required,
    options: property.options,
  };
}

interface ValuesParams {
  readonly properties: readonly ItemProperty[];
  readonly typed: Readonly<Record<string, FieldInputValue>>;
}

/** A carga no tipo de cada campo, como o `process` a confere; o campo em branco fica de fora. */
function payloadValues(params: ValuesParams): Record<string, unknown> {
  const { properties, typed } = params;
  const values: Record<string, unknown> = {};
  for (const property of properties) {
    const value = typed[property.name];
    if (property.type === 'boolean') {
      values[property.name] = value === true;
    } else if (typeof value === 'string' && value !== '') {
      values[property.name] =
        property.type === 'number' ? Number(value) : value;
    }
  }
  return values;
}

export interface SentEvent {
  readonly key: string;
  readonly values?: Readonly<Record<string, unknown>>;
}

export interface EventAnswerFormProps {
  readonly summary: string;
  readonly inputLabel: string;
  readonly buttonLabel: string;
  readonly color: 'danger' | 'primary';
  readonly type: EventDefinitionType;
  readonly options: readonly string[];
  readonly declarations: Declarations;
  readonly busy: boolean;
  readonly initialKey?: string;
  readonly onSend: (event: SentEvent) => void;
}

/** O que chega de fora numa etapa aberta: qual declaração e os dados que ela leva. */
export function EventAnswerForm({
  summary,
  inputLabel,
  buttonLabel,
  color,
  type,
  options,
  declarations,
  busy,
  initialKey = '',
  onSend,
}: Readonly<EventAnswerFormProps>) {
  const id = useId();
  const [typedKey, setTypedKey] = useState(initialKey);
  const [typed, setTyped] = useState<Readonly<Record<string, FieldInputValue>>>(
    {},
  );
  const key = typedKey.trim();
  const properties = payloadProperties({ declarations, type, key });

  function send() {
    const values = payloadValues({ properties, typed });
    onSend({ key, ...(properties.length > 0 && { values }) });
  }

  return (
    <details>
      <summary className="small">{summary}</summary>
      <div className="d-grid gap-2 pt-2">
        <CFormInput
          id={`${id}-key`}
          size="sm"
          label={inputLabel}
          list={`${id}-options`}
          className="font-monospace"
          value={typedKey}
          onChange={(event) => setTypedKey(event.target.value)}
        />
        <datalist id={`${id}-options`}>
          {options.map((option) => (
            <option key={option} value={option} />
          ))}
        </datalist>
        {properties.map((property) => (
          <FieldInput
            key={property.name}
            id={`${id}-${property.name}`}
            field={fieldOf(property)}
            value={typed[property.name]}
            onChange={(value) =>
              setTyped((current) => ({ ...current, [property.name]: value }))
            }
          />
        ))}
        <CButton
          size="sm"
          color={color}
          variant="outline"
          type="button"
          disabled={busy || key === ''}
          onClick={send}
        >
          {buttonLabel}
        </CButton>
      </div>
    </details>
  );
}
