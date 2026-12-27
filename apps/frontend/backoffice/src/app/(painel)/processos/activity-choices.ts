import type {
  ActivityProperty,
  ActivityType,
} from '@/shared/api/activity-type-contract';
import type { ConnectionData } from '@/shared/api/connection-contract';
import type { FieldType } from '@/shared/process/fields';

import type { BlockKind } from './model/blocks';
import type { ActivityResult, OfferedData } from './model/data-catalog';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import { shapedActivity } from './model/operation-activity';

/** Uma leitura do serviço para o editor: em andamento, com falha (e a nova tentativa) ou pronta. */
export type ChoiceReading<T> =
  | { readonly kind: 'loading' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly retry: () => void;
    }
  | { readonly kind: 'ready'; readonly value: T };

/** O que o bloco de atividade escolhe: as atividades do catálogo e as conexões do espaço de trabalho. */
export interface ActivityChoices {
  readonly activities: ChoiceReading<readonly ActivityType[]>;
  readonly connections: ChoiceReading<readonly ConnectionData[]>;
}

/** O editor montado sem o serviço (nos testes de componente): nenhuma atividade e nenhuma conexão. */
export const NO_ACTIVITY_CHOICES: ActivityChoices = {
  activities: { kind: 'ready', value: [] },
  connections: { kind: 'ready', value: [] },
};

type ActivityVersion = Pick<ActivityType, 'name' | 'version'>;

/** Como o bloco grava a atividade: `<nome>.v<versão>`, o mesmo nome da atividade no Temporal. */
export function activityId(activity: ActivityVersion): string {
  return `${activity.name}.v${activity.version}`;
}

/** A atividade como as listas de escolha a mostram. */
export function activityLabel(activity: ActivityType): string {
  return `${activity.title} (versão ${activity.version})`;
}

export interface FindActivityParams {
  readonly activities: readonly ActivityType[];
  /** O `activityType` gravado no bloco. */
  readonly id: string | undefined;
}

export function findActivity(
  params: FindActivityParams,
): ActivityType | undefined {
  const { activities, id } = params;
  return activities.find((activity) => activityId(activity) === id);
}

export interface AcceptsActivityParams {
  readonly kind: BlockKind;
  readonly activity: ActivityType;
  /** O bloco chama a operação de uma interface do processo. */
  readonly callsOperation?: boolean;
}

/**
 * A tarefa automatizada aceita qualquer atividade. O envio de mensagem só aceita a de mensagem, a não ser que chame uma
 * operação declarada: aí é a operação que diz a mensagem, e serve qualquer atividade que chame o serviço.
 */
export function acceptsActivity(params: AcceptsActivityParams): boolean {
  const { kind, activity, callsOperation = false } = params;
  return (
    kind !== 'send-message' || callsOperation || activity.category === 'message'
  );
}

function newestByName(
  activities: readonly ActivityType[],
): Map<string, ActivityType> {
  const newest = new Map<string, ActivityType>();
  for (const activity of activities) {
    const known = newest.get(activity.name);
    if (known === undefined || activity.version > known.version) {
      newest.set(activity.name, activity);
    }
  }
  return newest;
}

export interface OfferedActivitiesParams
  extends Omit<AcceptsActivityParams, 'activity'> {
  readonly activities: readonly ActivityType[];
  /** O `activityType` que o bloco já usa, que continua na lista mesmo quando não é a versão mais nova. */
  readonly current: string | undefined;
}

/**
 * As atividades que o seletor do bloco oferece, na ordem do catálogo: a versão mais nova de cada atividade que o tipo
 * do bloco aceita e, se o bloco já usa uma versão mais velha, também ela.
 */
export function offeredActivities(
  params: OfferedActivitiesParams,
): readonly ActivityType[] {
  const { activities, current, ...accepts } = params;
  const newest = newestByName(activities);
  const offered: ActivityType[] = [];
  for (const activity of activities) {
    const isNewest = newest.get(activity.name) === activity;
    const isCurrent = activityId(activity) === current;
    if ((isNewest || isCurrent) && acceptsActivity({ ...accepts, activity })) {
      offered.push(activity);
    }
  }
  return offered;
}

export interface CompatibleConnectionsParams {
  readonly connections: readonly ConnectionData[];
  readonly activity: ActivityType;
}

/** As conexões do espaço com o tipo de conexão que a atividade usa. */
export function compatibleConnections(
  params: CompatibleConnectionsParams,
): readonly ConnectionData[] {
  const { connections, activity } = params;
  return connections.filter(
    (connection) => connection.type === activity.connectionType,
  );
}

/** O tipo de campo do painel que descreve a propriedade: o mesmo das condições e dos campos a preencher. */
export function propertyFieldType(property: ActivityProperty): FieldType {
  if (property.type === 'boolean') {
    return 'checkbox';
  }
  if (property.type === 'number') {
    return 'number';
  }
  if (property.date) {
    return 'date';
  }
  return property.options.length > 0 ? 'choice' : 'text';
}

const PROPERTY_TYPE_LABEL: Readonly<Record<FieldType, string>> = {
  text: 'texto',
  'long-text': 'texto',
  number: 'número',
  date: 'data',
  choice: 'opção da lista',
  checkbox: 'sim ou não',
  list: 'lista',
  group: 'linhas',
  file: 'arquivo',
};

/** O tipo da propriedade como a tela o descreve ao lado do nome. */
export function propertyTypeLabel(property: ActivityProperty): string {
  if (property.structure !== undefined) {
    return property.structure === 'list' ? 'lista' : 'objeto';
  }
  return PROPERTY_TYPE_LABEL[propertyFieldType(property)];
}

function offeredResult(property: ActivityProperty): OfferedData {
  const { name: key, title: label, list } = property;
  if (list === undefined) {
    return { key, label, type: propertyFieldType(property) };
  }
  const payloadList = list.source ? undefined : { repeatable: list.repeatable };
  return { key, label, type: 'list', ...(payloadList && { payloadList }) };
}

/** Os campos do resultado da atividade como os blocos seguintes os leem: `etapas.<bloco>.<campo>`. */
export function activityResultData(
  activity: ActivityType,
): readonly OfferedData[] {
  return activity.output.map(offeredResult);
}

/**
 * Os campos do resultado de cada atividade, para as sugestões de expressão; nenhum enquanto o catálogo não chega. Sem as
 * definições do processo, a atividade guiada não tem resultado.
 */
export function activityResultOf(
  choices: ActivityChoices,
  declarations: Declarations = EMPTY_DECLARATIONS,
): ActivityResult {
  const { activities } = choices;
  if (activities.kind !== 'ready') {
    return () => [];
  }
  return ({ activityType, operationRef }) => {
    const activity = findActivity({
      activities: activities.value,
      id: activityType,
    });
    if (activity === undefined) {
      return [];
    }
    const shaped = shapedActivity({ activity, declarations, operationRef });
    return shaped === undefined ? [] : activityResultData(shaped);
  };
}

export interface KeepsConnectionParams {
  readonly choices: ActivityChoices;
  /** A conexão gravada no bloco. */
  readonly connectionId: string | undefined;
  /** A atividade que o bloco tinha, quando ela está no catálogo. */
  readonly previous: ActivityType | undefined;
  readonly next: ActivityType;
}

/**
 * Se a conexão do bloco serve à atividade escolhida: pelo tipo da conexão, quando a lista do espaço chegou, ou pelo tipo
 * de conexão da atividade anterior, quando não.
 */
export function keepsConnection(params: KeepsConnectionParams): boolean {
  const { choices, connectionId, previous, next } = params;
  if (connectionId === undefined || connectionId === '') {
    return false;
  }
  const { connections } = choices;
  if (connections.kind === 'ready') {
    const connection = connections.value.find(
      (candidate) => candidate.connectionId === connectionId,
    );
    return connection?.type === next.connectionType;
  }
  return previous?.connectionType === next.connectionType;
}
