import type {
  Declarations,
  EventDeclaration,
  EventDefinitionType,
  ItemDefinition,
} from './model/declarations';
import {
  declarationCode,
  declaredOfType,
  declaredStructure,
  EVENT_TYPE_SPECS,
} from './model/event-types';
import {
  type StructureField,
  structureFieldsOf,
} from './model/structure-fields';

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

export interface PayloadItemParams extends EventKeysParams {
  readonly key: string;
}

/** O item da carga da primeira declaração com a chave e uma estrutura. */
function payloadItem(params: PayloadItemParams): ItemDefinition | undefined {
  const { declarations, type, key } = params;
  for (const declaration of declaredOfType(declarations, type)) {
    const item = declaredStructure({ declaration, type, declarations });
    if (keyOf(declaration, type) === key && item !== undefined) {
      return item;
    }
  }
  return undefined;
}

/** Os campos da carga da primeira declaração com a chave e uma estrutura. */
export function payloadFields(
  params: PayloadItemParams,
): readonly StructureField[] {
  return structureFieldsOf(payloadItem(params));
}
