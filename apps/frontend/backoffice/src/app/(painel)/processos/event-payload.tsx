import { useId } from 'react';

import type { FieldInputValue, StepField } from '@/shared/process/fields';

import {
  type Declarations,
  type EventDeclaration,
  type EventDefinitionType,
  type ItemProperty,
  propertiesOf,
} from './model/declarations';
import {
  declarationCode,
  declaredOfType,
  declaredStructure,
  EVENT_TYPE_SPECS,
} from './model/event-types';
import { FieldInput } from './simulation-field-input';

/** O que diz qual declaração chegou: o código do erro e da escalação, e o nome do sinal e da mensagem. */
function keyOf(
  declaration: EventDeclaration,
  type: EventDefinitionType,
): string | undefined {
  return EVENT_TYPE_SPECS[type].codeMember === undefined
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

export interface PayloadPropertiesParams extends EventKeysParams {
  readonly key: string;
}

/** Os campos da carga da primeira declaração com a chave e uma estrutura. */
export function payloadProperties(
  params: PayloadPropertiesParams,
): readonly ItemProperty[] {
  const { declarations, type, key } = params;
  for (const declaration of declaredOfType(declarations, type)) {
    const item = declaredStructure({ declaration, type, declarations });
    if (keyOf(declaration, type) === key && item !== undefined) {
      return propertiesOf(item);
    }
  }
  return [];
}

/** O que a pessoa digitou em cada campo da carga, pelo nome dele. */
export type TypedPayload = Readonly<Record<string, FieldInputValue>>;

export interface PayloadValuesParams {
  readonly properties: readonly ItemProperty[];
  readonly typed: TypedPayload;
}

/** A carga no tipo de cada campo, como o serviço a confere; o campo em branco fica de fora. */
export function payloadValues(
  params: PayloadValuesParams,
): Record<string, unknown> {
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

/** Todo campo obrigatório da estrutura está preenchido; a caixa de marcação sempre tem valor. */
export function isPayloadComplete(params: PayloadValuesParams): boolean {
  const values = payloadValues(params);
  return params.properties.every(
    (property) => !property.required || Object.hasOwn(values, property.name),
  );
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

export interface PayloadInputsProps extends PayloadValuesParams {
  readonly onType: (typed: TypedPayload) => void;
}

/** Um campo por dado da carga, no tipo dele. */
export function PayloadInputs({
  properties,
  typed,
  onType,
}: Readonly<PayloadInputsProps>) {
  const id = useId();
  return (
    <>
      {properties.map((property) => (
        <FieldInput
          key={property.name}
          id={`${id}-${property.name}`}
          field={fieldOf(property)}
          value={typed[property.name]}
          onChange={(value) => onType({ ...typed, [property.name]: value })}
        />
      ))}
    </>
  );
}
