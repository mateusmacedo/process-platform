import type {
  AssigneeRecord,
  BoundaryClockRecord,
  CandidateRecord,
  DataItem,
  DataValue,
  InitialValue,
  OutcomeKind,
  ProgressRecord,
  TerminationRecord,
} from './records';
import type { ScriptedRepetition } from './repetition-records';

/** O que uma etapa resolvida sem pessoa deixou para as seguintes, como o interpretador guardaria. */
export interface ScriptStepData {
  readonly values?: Readonly<Record<string, DataValue>>;
  /** O nome da saída seguida, como "Baixo" numa decisão automática. */
  readonly exit?: string;
  readonly inputs?: Readonly<Record<string, DataValue>>;
}

/**
 * A espera que não é de pessoa nem de marco: sem tarefa. `time` vence quando o teste chama `runs.elapse`; `signal` segue
 * quando o painel registra o evento do bloco (o prazo é opcional); `message`, quando ele registra a mensagem declarada que
 * o bloco espera; `child` corre a filha pelo roteiro do processo chamado (`called` do bloco), e a mãe segue quando ela
 * termina; `activity` vai ao worker pelo `activityType` e pelo `connectionId` do bloco (semântica 3, conexão semeada no
 * `process`) e fica em curso até o teste a terminar.
 */
export type ScriptWait =
  | { readonly kind: 'time'; readonly dueAt: string }
  | { readonly kind: 'signal'; readonly dueAt?: string }
  | { readonly kind: 'message'; readonly dueAt?: string }
  | { readonly kind: 'child' }
  | { readonly kind: 'activity' };

/** Uma etapa em que a execução para: o endereço do bloco no desenho e, na espera de um marco, o nome do marco. */
export interface ScriptStep {
  readonly step: string;
  /** Com ela, a etapa é um temporizador, uma espera por sinal ou mensagem, uma execução filha ou uma atividade, e não uma tarefa de pessoa. */
  readonly wait?: ScriptWait;
  /** Com ele, a etapa espera o `board` levar o card ao marco, e não uma pessoa. */
  readonly milestone?: string;
  /**
   * Os valores com que os campos da etapa começam, pelo id do campo: o que o interpretador calcularia pelas expressões
   * de valor inicial, que o e2e não avalia.
   */
  readonly initialValues?: Readonly<Record<string, InitialValue>>;
  /** As etapas que o `run` resolveu sozinho no caminho até esta (uma decisão automática), pelo endereço. */
  readonly passedThrough?: Readonly<Record<string, ScriptStepData>>;
  /**
   * Quem responde pela tarefa da etapa, já resolvido pelo `run` (o responsável do cartão chega como a pessoa dele);
   * sem ele, qualquer membro com a permissão.
   */
  readonly assignee?: AssigneeRecord;
  /**
   * Os candidatos do bloco, no lugar do responsável e já resolvidos pelo `run`; a lista vazia é a etapa cujos candidatos
   * não deram em ninguém, e só quem distribui as tarefas a vê.
   */
  readonly candidates?: readonly CandidateRecord[];
  /** O instante em que a tarefa vence, como o `run` o calcula pelo prazo do bloco; sem ele, a tarefa não vence. */
  readonly dueAt?: string;
  /**
   * O andamento dos Laços que o interpretador contaria ao chegar a esta etapa, pelo endereço do Laço: o `run` o devolve
   * em `stepStates.progress` enquanto a parada está em curso.
   */
  readonly loopProgress?: Readonly<Record<string, ProgressRecord>>;
  /**
   * Com ela, a etapa é um "para cada": a lista que o interpretador leria da fonte do bloco, que o e2e não avalia. O
   * teto vem do bloco no desenho, e o `run` simulado abre os itens até ele.
   */
  readonly items?: readonly DataItem[];
  /** Os relógios das bordas de tempo da etapa e dos blocos que a contêm; a borda sem relógio não aparece como ativa. */
  readonly boundaryClocks?: readonly BoundaryClockRecord[];
  /** Com ela, a etapa se repete, e cada instância é uma tarefa. */
  readonly repetition?: ScriptedRepetition;
}

/** Uma parada da execução: as etapas abertas ao mesmo tempo; o texto é o endereço de uma etapa que espera uma pessoa. */
export type ScriptStop = readonly (string | ScriptStep)[];

/** A etapa da parada: o texto é só o endereço. */
export function stepOf(entry: string | ScriptStep): ScriptStep {
  return typeof entry === 'string' ? { step: entry } : entry;
}

/**
 * O caminho que a execução de um processo percorre no e2e, porque o `run` simulado não interpreta o desenho: as
 * paradas em ordem (a seguinte abre quando todas as etapas da atual foram decididas) e o desfecho depois da última.
 */
export interface RunScript {
  readonly processId: string;
  readonly stops: readonly ScriptStop[];
  /** Sem ele, `completed`. */
  readonly outcome?: OutcomeKind;
  /** O Fim com término a que o último caminho chega; sem ele, a execução acaba num Fim comum. */
  readonly termination?: TerminationRecord;
}

/** O "Processo de exemplo" da base do e2e: "Primeira etapa" e o fim. */
export const EXAMPLE_RUN: RunScript = {
  processId: 'process-1',
  stops: [['task-1']],
};

/**
 * O "Pedido de compra" com o valor alto: o pedido, a aprovação, a decisão pelo valor (que o `run` avalia sozinho), as
 * cotações e a reserva em paralelo, a conferência dentro do subprocesso "Pagamento" e o fim "Compra feita".
 */
export const PURCHASE_RUN: RunScript = {
  processId: 'process-purchase',
  stops: [
    ['request'],
    ['approve'],
    ['quote', 'reserve'],
    ['payment/pay-check'],
  ],
};

/** O "Pedido de compra" com a aprovação rejeitada: depois dela, o fim "Compra recusada". */
export const REFUSED_PURCHASE_RUN: RunScript = {
  processId: 'process-purchase',
  stops: [['request'], ['approve']],
  outcome: 'rejected',
};
