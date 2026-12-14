import type { ConnectionType } from './connection-contract';

/** O que a atividade faz: chama um destino (`request`) ou envia uma mensagem (`message`). */
export type ActivityCategory = 'request' | 'message';

export const ACTIVITY_CATEGORIES: readonly ActivityCategory[] = [
  'request',
  'message',
];

/** O tipo de valor de uma propriedade da entrada ou da saída, no recorte do ADR 0035. */
export type ActivityValueType = 'string' | 'number' | 'boolean';

export const ACTIVITY_VALUE_TYPES: readonly ActivityValueType[] = [
  'string',
  'number',
  'boolean',
];

/** Uma propriedade do esquema da entrada ou da saída da atividade. */
export interface ActivityProperty {
  /** O nome da propriedade no esquema: a `key` da entrada no bloco e o campo do resultado nas expressões. */
  readonly name: string;
  readonly title: string;
  readonly type: ActivityValueType;
  /** Só em `string`: o texto é uma data `AAAA-MM-DD`. */
  readonly date: boolean;
  /** Só em `string`: os valores aceitos, quando a lista é fechada. */
  readonly options: readonly string[];
  readonly required: boolean;
}

/**
 * Uma entrada do catálogo de atividades, como o `process` a devolve: uma versão de uma atividade. Ficam de fora o
 * perfil, o tempo limite e as retentativas, que são do worker e não do editor.
 */
export interface ActivityType {
  readonly name: string;
  readonly version: number;
  readonly title: string;
  readonly description: string;
  readonly category: ActivityCategory;
  /** O tipo da conexão que a atividade usa. */
  readonly connectionType: ConnectionType;
  readonly input: readonly ActivityProperty[];
  readonly output: readonly ActivityProperty[];
}
