import type {
  AssigneeRecord,
  DataItem,
  DataRow,
  FieldValue,
  InitialValue,
} from './records';

export type RepetitionMode = 'sequential' | 'parallel';

/** O item de uma instância: um valor da lista de origem ou uma linha do grupo, pela chave de cada subcampo. */
export type InstanceItem = DataItem | DataRow;

/** A instância da etapa que se repete, que a tarefa, a etapa em curso e a intervenção dela levam. */
export interface InstanceRecord {
  readonly mode: RepetitionMode;
  /** O número da instância, a partir de um. */
  readonly loopCounter: number;
  readonly instancesToGenerate: number;
  /** Só na origem por item de uma lista. */
  readonly item?: InstanceItem;
}

/** O que uma instância respondeu, pela chave do dado: os campos, a saída seguida e a observação. */
export type InstanceAnswer = Readonly<Record<string, FieldValue>>;

/** A repetição em curso numa etapa, como o interpretador a guarda. */
export interface RepetitionRecord {
  readonly mode: RepetitionMode;
  readonly total: number;
  /** Quantas instâncias já abriram; a seguinte é a desta posição. */
  readonly opened: number;
  /** As que uma pessoa respondeu. */
  readonly completed: number;
  /** As que terminaram sem resposta: vencidas ou dispensadas. */
  readonly terminated: number;
  /** A resposta de cada instância, na posição dela; `null` enquanto ela não responde. */
  readonly answers: readonly (InstanceAnswer | null)[];
}

/** A retirada da tarefa pelo processo, antes de alguém a decidir. */
export interface WithdrawalRecord {
  readonly reason: string;
  readonly withdrawnAt: string;
}

/** Uma instância do roteiro: o que o interpretador calcularia para ela. */
export interface ScriptedInstance {
  readonly item?: InstanceItem;
  /** Quem recebe a instância, na origem por candidato; sem ele, vale o responsável da etapa do roteiro. */
  readonly candidate?: AssigneeRecord;
  /** Sem eles, valem os da etapa do roteiro. */
  readonly initialValues?: Readonly<Record<string, InitialValue>>;
}

/** Quando a condição de conclusão do bloco fica verdadeira, dito pelo roteiro porque o e2e não avalia expressão. */
export interface ScriptedEnding {
  /** O nome da saída que conta, como "Aprovado". */
  readonly exit: string;
  /** Quantas respostas com ela encerram a etapa. */
  readonly answers: number;
}

/**
 * A repetição de uma etapa do roteiro. O modo e o teto vêm do bloco publicado (`repetition`); o resultado das
 * expressões, que o e2e não avalia, vem daqui.
 */
export interface ScriptedRepetition {
  /** As instâncias que a origem daria, uma ou mais. */
  readonly instances: readonly ScriptedInstance[];
  readonly endsWith?: ScriptedEnding;
  /** A mensagem da origem que não se calcula na chegada: a etapa para numa intervenção, e o `retry` a calcula. */
  readonly failure?: string;
}
