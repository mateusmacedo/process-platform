/**
 * A atividade guiada por operação (`http.operation` e `soap.call`): a do catálogo com a entrada e a saída tiradas das
 * mensagens da operação escolhida no bloco, e o que o bloco muda quando a pessoa escolhe a operação.
 */
import type {
  ActivityProperty,
  ActivityType,
} from '@/shared/api/activity-type-contract';

import type { BlockData } from './blocks';
import type { Declarations, ItemProperty, PropertyType } from './declarations';
import { messageStructure } from './event-types';
import { findOperation, type OperationDeclaration } from './interfaces';
import {
  findBinding,
  findEndPoint,
  type ServiceBinding,
  type TransportKind,
} from './service-contracts';
import {
  type ListField,
  type StructureField,
  structureFieldsOf,
} from './structure-fields';
import { leafPaths } from './structure-paths';

const ACTIVITY_BY_TRANSPORT: Readonly<Record<TransportKind, string>> = {
  http: 'http.operation',
  soap: 'soap.call',
};

export interface OperationRefParams {
  readonly declarations: Declarations;
  readonly operationRef: string | undefined;
}

export interface BoundOperation {
  readonly operation: OperationDeclaration;
  readonly binding: ServiceBinding;
  /** A conexão que o contrato usa; ausente quando ninguém a escolheu. */
  readonly connectionId: string | undefined;
}

/** A operação escolhida que um contrato importado sabe chamar; `undefined` nas demais. */
export function boundOperation({
  declarations,
  operationRef,
}: OperationRefParams): BoundOperation | undefined {
  if (operationRef === undefined) {
    return undefined;
  }
  const operation = findOperation({
    declarations,
    id: operationRef,
  })?.operation;
  const ref = operation?.implementationRef;
  if (operation === undefined || ref === undefined) {
    return undefined;
  }
  const found = findBinding({ declarations, id: ref });
  if (found === undefined) {
    return undefined;
  }
  const { contract, binding } = found;
  const endPoint = findEndPoint({ declarations, id: contract.endPointRef });
  return { operation, binding, connectionId: endPoint?.connectionId };
}

const SCALAR_TYPE: Readonly<Record<PropertyType, ActivityProperty['type']>> = {
  text: 'string',
  date: 'string',
  choice: 'string',
  number: 'number',
  boolean: 'boolean',
};

interface NamedParams {
  readonly name: string;
  readonly title: string;
  readonly required: boolean;
}

function scalarProperty(
  params: NamedParams & Pick<ItemProperty, 'type' | 'options'>,
): ActivityProperty {
  const { name, title, required, type, options } = params;
  return {
    name,
    title: title.trim() || name,
    type: SCALAR_TYPE[type],
    date: type === 'date',
    options: type === 'choice' ? options : [],
    required,
  };
}

interface StructuredParams extends NamedParams {
  readonly structure: 'object' | 'list';
}

function structuredProperty(params: StructuredParams): ActivityProperty {
  const { name, title, required, structure } = params;
  return {
    name,
    title: title.trim() || name,
    type: 'string',
    date: false,
    options: [],
    required,
    structure,
  };
}

function inputProperty(field: StructureField): ActivityProperty {
  if (field.type === 'group') {
    return structuredProperty({ ...field, structure: 'object' });
  }
  if (field.type === 'list') {
    return structuredProperty({ ...field, structure: 'list' });
  }
  return scalarProperty(field);
}

/** Cada item abre uma instância quando é um texto, um número ou uma linha só com valores simples. */
function listTraits({
  item,
}: ListField): NonNullable<ActivityProperty['list']> {
  if (item.type === 'group') {
    const simple = item.fields.every(
      (field) => field.type !== 'group' && field.type !== 'list',
    );
    return { repeatable: simple, source: false };
  }
  const simple = item.type !== 'boolean';
  return { repeatable: simple, source: simple };
}

/** Cada valor simples da resposta pelo caminho inteiro, como `cliente.nome`, e cada lista inteira. */
function outputProperties(
  fields: readonly StructureField[],
): readonly ActivityProperty[] {
  return leafPaths(fields).map(({ path, label, field }) => {
    const named = { name: path, title: label, required: field.required };
    if (field.type === 'list') {
      const property = structuredProperty({ ...named, structure: 'list' });
      return { ...property, list: listTraits(field) };
    }
    return scalarProperty({
      ...named,
      type: field.type,
      options: field.options,
    });
  });
}

export interface MessageFieldsParams {
  readonly declarations: Declarations;
  readonly messageRef: string | undefined;
}

export function fieldsOfMessage({
  declarations,
  messageRef,
}: MessageFieldsParams): readonly StructureField[] {
  return messageRef === undefined
    ? []
    : structureFieldsOf(messageStructure({ messageRef, declarations }));
}

export interface ShapedActivityParams extends OperationRefParams {
  readonly activity: ActivityType;
}

/**
 * A atividade como o bloco a usa: a comum como está no catálogo; a guiada com os campos da operação escolhida, ou
 * `undefined` sem uma operação que ela possa chamar.
 */
export function shapedActivity({
  activity,
  declarations,
  operationRef,
}: ShapedActivityParams): ActivityType | undefined {
  if (activity.contract !== 'operation') {
    return activity;
  }
  const bound = boundOperation({ declarations, operationRef });
  if (
    bound === undefined ||
    ACTIVITY_BY_TRANSPORT[bound.binding.transport] !== activity.name
  ) {
    return undefined;
  }
  const { inMessageRef, outMessageRef } = bound.operation;
  return {
    ...activity,
    input: fieldsOfMessage({ declarations, messageRef: inMessageRef }).map(
      inputProperty,
    ),
    output: outputProperties(
      fieldsOfMessage({ declarations, messageRef: outMessageRef }),
    ),
  };
}

export interface BlockActivitiesParams extends OperationRefParams {
  readonly activities: readonly ActivityType[];
  /** O `activityType` gravado no bloco. */
  readonly current: string | undefined;
}

function activityId({ name, version }: ActivityType): string {
  return `${name}.v${version}`;
}

/**
 * O catálogo visto pelo bloco: a guiada só com uma operação do transporte dela. A que o bloco já usa e perdeu a operação
 * continua na lista, marcada, para a tela dizer o que falta.
 */
export function blockActivities({
  activities,
  current,
  declarations,
  operationRef,
}: BlockActivitiesParams): readonly ActivityType[] {
  return activities.flatMap((activity) => {
    const shaped = shapedActivity({ activity, declarations, operationRef });
    if (shaped !== undefined) {
      return [shaped];
    }
    return activityId(activity) === current
      ? [{ ...activity, unbound: true as const }]
      : [];
  });
}

export interface GuidedChangeParams {
  readonly data: BlockData;
  readonly operationRef: string | undefined;
  readonly declarations: Declarations;
  readonly activities: readonly ActivityType[];
}

function newestGuided(
  activities: readonly ActivityType[],
  name: string,
): ActivityType | undefined {
  return activities
    .filter((activity) => activity.name === name)
    .toSorted((first, second) => second.version - first.version)[0];
}

/** Sem a operação, a atividade guiada sai do bloco com os campos dela; a conexão fica. */
interface LeavingParams {
  readonly data: BlockData;
  readonly activities: readonly ActivityType[];
}

function leaveGuided({ data, activities }: LeavingParams): Partial<BlockData> {
  const current = activities.find(
    (activity) => activityId(activity) === data.activityType,
  );
  return current?.contract === 'operation'
    ? { activityType: undefined, inputMappings: undefined }
    : {};
}

/**
 * O que a operação escolhida muda na atividade do bloco: com contrato importado, a atividade vem do transporte, a
 * conexão do ponto de acesso e as expressões ficam só nos campos que a operação tem.
 */
export function guidedChange({
  data,
  operationRef,
  declarations,
  activities,
}: GuidedChangeParams): Partial<BlockData> {
  const bound = boundOperation({ declarations, operationRef });
  const entry =
    bound &&
    newestGuided(activities, ACTIVITY_BY_TRANSPORT[bound.binding.transport]);
  const shaped =
    entry && shapedActivity({ activity: entry, declarations, operationRef });
  if (bound === undefined || shaped === undefined) {
    return leaveGuided({ data, activities });
  }
  const fields = new Set(shaped.input.map(({ name }) => name));
  const kept = (data.inputMappings ?? []).filter(({ key }) => fields.has(key));
  return {
    activityType: activityId(shaped),
    connectionId: bound.connectionId ?? data.connectionId,
    inputMappings: kept.length > 0 ? kept : undefined,
  };
}
