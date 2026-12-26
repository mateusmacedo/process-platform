import type { GroupKind } from '@/shared/api/access-contract';
import type { StepField } from '@/shared/process/fields';

import type { EventCapability, EventDefinition } from './declarations';
import type { EdgeAnchors } from './edge-anchors';
import type { StepRepetition } from './repetition';

export type BlockKind =
  | 'start'
  | 'task'
  | 'human-task'
  | 'approval'
  | 'automated-task'
  | 'script-task'
  | 'for-each'
  | 'send-message'
  | 'receive-task'
  | 'wait-event'
  | 'throw-event'
  | 'timer'
  | 'decision'
  | 'event-gateway'
  | 'merge'
  | 'inclusive-split'
  | 'inclusive-join'
  | 'parallel-split'
  | 'parallel-join'
  | 'loop'
  | 'exception'
  | 'subprocess'
  | 'end'
  | 'annotation'
  | 'data-object';

/** Um caminho de saída de uma decisão ou abertura; o `id` também é o id do ponto de saída dele. */
export interface Branch {
  readonly id: string;
  readonly label: string;
  readonly condition?: string;
  readonly description?: string;
}

export type StartTrigger = 'manual' | 'message' | 'schedule';
export type TimerMode = 'duration' | 'until';
export type ExceptionTrigger = 'error' | 'timeout';

export type DurationUnit = 'minutes' | 'hours' | 'days' | 'weeks';

/** Intervalo de tempo: quantidade inteira e positiva numa unidade de relógio. */
export interface Duration {
  readonly amount: number;
  readonly unit: DurationUnit;
}

export type ScheduleRecurrence = 'once' | 'daily' | 'weekly' | 'monthly';

/** Dia do mês do agendamento mensal: 1 a 28, que todo mês tem, ou o último dia. */
export type MonthDay = number | 'last';

/** Quando o processo começa sozinho; cada recorrência usa só os campos dela. */
export interface Schedule {
  readonly recurrence: ScheduleRecurrence;
  /** Horário `HH:MM`, de 00:00 a 23:59. */
  readonly time: string;
  /** Data `AAAA-MM-DD`, só na execução única. */
  readonly date?: string;
  /** Dia da semana de 0 (domingo) a 6 (sábado), só na semanal. */
  readonly weekday?: number;
  readonly monthDay?: MonthDay;
}

export type MessageChannel = 'email' | 'sms' | 'messaging-app' | 'in-app';

export type EndOutcome =
  | 'completed'
  | 'rejected'
  | 'cancelled'
  | 'expired'
  | 'other';

/** As formas do responsável, com o nome que o documento grava. */
export type AssigneeKind = 'role' | 'person' | 'card-assignee';

/**
 * Quem responde pela tarefa humana ou pela aprovação: um papel do workspace ou uma pessoa que participa dele, pelo id,
 * ou o responsável do cartão, sem id. O papel e a pessoa ficam sem `id` enquanto não foram escolhidos, e a validação do
 * serviço aponta o responsável incompleto.
 */
export interface Assignee {
  readonly kind: AssigneeKind;
  readonly id?: string;
}

/** O que um candidato do desenho aponta; "qualquer membro" não é um deles, porque é a falta do campo. */
export type StepCandidateKind = AssigneeKind | GroupKind;

/**
 * Quem pode assumir a tarefa humana ou a aprovação: uma pessoa, um papel, um grupo, um cargo ou uma unidade do
 * workspace, pelo id ou por uma expressão, ou o responsável do cartão, sem os dois.
 */
export interface StepCandidate {
  readonly kind: StepCandidateKind;
  readonly id?: string;
  /** A expressão que diz quem é, no lugar do id; a execução a calcula quando a tarefa abre. */
  readonly expression?: string;
  /** A expressão que dá uma pessoa: o candidato passa a valer só para quem também está numa unidade dela. */
  readonly sameUnitAs?: string;
}

/** O que acontece quando o prazo de atendimento da tarefa humana ou da aprovação vence. */
export type ExpiryPolicy = 'expired-path' | 'open-incident' | 'reassign';

/** O que a execução filha faz quando a mãe é cancelada: é cancelada junto ou termina sozinha. */
export type CancelPropagation = 'cancel' | 'let-finish';

/** Um dado calculado por uma expressão: a entrada ou a saída de um subprocesso. */
export interface DataMapping {
  readonly id: string;
  /** Nome do dado nas expressões. */
  readonly key: string;
  readonly expression: string;
}

/** A carga que um Fim de erro lança por uma definição: uma expressão por campo da estrutura do erro. */
export interface EventInput {
  readonly definitionId: string;
  /** A `key` de cada expressão é o nome do campo na estrutura. */
  readonly mappings: readonly DataMapping[];
}

/** Os dados que uma borda captura por uma definição, lidos depois como `etapas.<chave>.<campo>`. */
export interface EventOutput {
  readonly definitionId: string;
  readonly key: string;
}

/** Grafo interno de um subprocesso, salvo dentro do próprio bloco. */
export type InnerProcess = {
  readonly nodes: readonly GraphNode[];
  readonly edges: readonly GraphEdge[];
};

/** Versão publicada de outro processo que o subprocesso chama; o desenho dela vai copiado em `process`. */
export type CalledProcess = {
  readonly definitionId: string;
  readonly name: string;
  readonly version: number;
};

// WHY: `type`, e não `interface`, porque o React Flow exige `data` atribuível a `Record<string, unknown>`, e só alias
// de tipo ganha a assinatura de índice implícita. Os campos são opcionais e planos: cada tipo de bloco usa os seus
// (lista em `conversion.ts`), e a conversão entre tipos só precisa saber quais deles somem.
export type BlockData = {
  readonly label: string;
  readonly description?: string;
  readonly laneId?: string;
  readonly branches?: readonly Branch[];
  readonly defaultBranchId?: string;
  readonly trigger?: StartTrigger;
  readonly schedule?: Schedule;
  readonly triggerMessage?: string;
  readonly role?: string;
  /** Sem ele, a tarefa é de qualquer membro com a permissão de decidir tarefas. */
  readonly assignee?: Assignee;
  /** Os candidatos, no lugar do responsável: qualquer um deles assume a tarefa. A lista vazia não publica. */
  readonly candidates?: readonly StepCandidate[];
  readonly instructions?: string;
  readonly expectedResult?: string;
  /** Prazo de atendimento; com ele, a tarefa humana e a aprovação ganham a saída "Prazo expirado". */
  readonly dueIn?: Duration;
  /**
   * O que fazer quando o prazo de atendimento vence; sem ele, vale `expired-path` (segue a saída "Prazo expirado").
   * Com `open-incident` ou `reassign`, a saída "Prazo expirado" não existe.
   */
  readonly onExpiry?: ExpiryPolicy;
  /** Quem recebe a tarefa quando o prazo vence com `onExpiry` `reassign`; sem ele, qualquer membro com a permissão. */
  readonly expiryAssignee?: Assignee;
  /**
   * Como desfazer a etapa, depois de concluída, se o processo for cancelado (até 500 caracteres); sem ele, a etapa não
   * compensa. Vale na tarefa humana, na aprovação, na tarefa automatizada e no envio de mensagem.
   */
  readonly compensation?: string;
  /** Quem desfaz a etapa; sem ele, o responsável do cartão. */
  readonly compensationAssignee?: Assignee;
  readonly system?: string;
  readonly operation?: string;
  readonly inputs?: string;
  readonly outputs?: string;
  readonly recipient?: string;
  readonly channel?: MessageChannel;
  readonly content?: string;
  /** A atividade do catálogo que a tarefa automatizada ou o envio executa: `<nome>.v<versão>`, como `http.request.v1`. */
  readonly activityType?: string;
  /** A conexão do espaço que a atividade usa; ela precisa ser do tipo de conexão da atividade. */
  readonly connectionId?: string;
  /**
   * A mensagem declarada que o envio leva, no lugar da atividade e com os dados em `inputMappings`, ou que a tarefa de
   * recebimento espera.
   */
  readonly messageRef?: string;
  /**
   * A operação de serviço que o bloco chama ou que troca a mensagem dele: a declarada numa interface do processo, a de
   * uma atividade do catálogo ou a da plataforma. Sem ela, vale a que `operationInForce` diz.
   */
  readonly operationRef?: string;
  /** A chave com que as etapas seguintes leem os dados recebidos pela tarefa; sem ela, eles não saem da tarefa. */
  readonly outputKey?: string;
  /** A expressão de cada campo da entrada da atividade; a `key` é o nome do campo no esquema da entrada. */
  readonly inputMappings?: readonly DataMapping[];
  /** O formato do script, como `text/x-cel`; a plataforma só executa esse, e a validação recusa outro. */
  readonly scriptFormat?: string;
  /** A expressão que devolve um mapa com os resultados que o bloco declara em `fields`. */
  readonly script?: string;
  readonly eventName?: string;
  /** Prazo da espera; sem ele, a espera não tem a saída "Prazo expirado". */
  readonly deadline?: Duration;
  readonly timerMode?: TimerMode;
  readonly duration?: Duration;
  /**
   * Data e horário com o deslocamento do navegador que gravou, `AAAA-MM-DDTHH:MM±HH:MM`; sem deslocamento (rascunho
   * antigo), vale o horário local de quem abre.
   */
  readonly until?: string;
  readonly pairId?: string;
  readonly exceptionTrigger?: ExceptionTrigger;
  /** Limite de tempo da tarefa, quando a exceção é por tempo esgotado. */
  readonly timeout?: Duration;
  readonly interrupting?: boolean;
  /** As definições contidas no bloco valem antes das referidas. */
  readonly eventDefinitions?: readonly EventDefinition[];
  readonly eventDefinitionRefs?: readonly string[];
  readonly eventInputs?: readonly EventInput[];
  readonly eventOutputs?: readonly EventOutput[];
  readonly goal?: string;
  readonly process?: InnerProcess;
  /** O subprocesso chama esta versão publicada; editar o desenho de dentro desliga a chamada. */
  readonly called?: CalledProcess;
  /**
   * O que a filha faz quando a mãe é cancelada; só vale com `called`. Sem ele, vale `cancel` (cancela a filha junto),
   * então as versões antigas não mudam.
   */
  readonly cancelPropagation?: CancelPropagation;
  readonly outcome?: EndOutcome;
  /** Nome do desfecho quando ele é "Outro". */
  readonly outcomeLabel?: string;
  /** Campos que a pessoa preenche ao resolver a etapa. */
  readonly fields?: readonly StepField[];
  /** Nome do bloco nas expressões (`etapas.<chave>`); sem ele, vale o sugerido pelo título. */
  readonly key?: string;
  /** A decisão segue sozinha pelas condições dos ramos, em vez de esperar a escolha de uma pessoa. */
  readonly automatic?: boolean;
  /** Entradas do subprocesso, calculadas com os dados do canvas de fora quando ele começa. */
  readonly dataInputs?: readonly DataMapping[];
  /** Saídas do subprocesso, calculadas com os dados do canvas interno quando ele termina. */
  readonly dataOutputs?: readonly DataMapping[];
  /** Marco do quadro: nome que o quadro vinculado liga a uma coluna, para mover o card quando a execução chega aqui. */
  readonly milestone?: string;
  /** Quantas passagens o Laço deixa repetir antes de sair pelo limite: um inteiro de 1 a 100, que a validação confere. */
  readonly maxPasses?: number;
  /** A lista que o "para cada" percorre: o caminho `etapas.<bloco>.<campo>` de um campo de lista de uma etapa anterior. */
  readonly source?: string;
  /** Quantos itens o "para cada" deixa abertos ao mesmo tempo: um inteiro de 1 a 100, que a validação confere. */
  readonly maxConcurrency?: number;
  /** O objeto de dados representa uma lista, e não um valor só. */
  readonly collection?: boolean;
  /** O item de dados das definições que o objeto de dados representa, pelo id. */
  readonly itemRef?: string;
  /** Do que a tarefa trata: uma expressão que o processo calcula ao abri-la. O texto comum é gravado entre aspas. */
  readonly subject?: string;
  /** Com que prioridade a tarefa nasce, de 0 a 10: o nível escrito como texto ou uma expressão que o calcula. */
  readonly priority?: string;
  /** Como a tarefa humana e a aprovação se repetem; com ela, a etapa tem uma saída só. */
  readonly repetition?: StepRepetition;
};

/** Dados próprios da conexão; o rótulo de um ramo vem do ramo, não daqui. */
export type LinkData = {
  readonly label?: string;
  /** Onde a pessoa prendeu cada ponta na borda do bloco; sem elas, valem os pontos de ligação. */
  readonly anchors?: EdgeAnchors;
};

export interface Point {
  readonly x: number;
  readonly y: number;
}

/** O mínimo de um bloco que as regras leem; os nós do React Flow já têm esse formato. */
export interface GraphNode {
  readonly id: string;
  readonly type?: string;
  readonly position: Point;
  readonly data: BlockData;
  readonly selected?: boolean;
  /** Tarefa à qual um Evento de exceção está preso; a posição dele é relativa a ela. */
  readonly parentId?: string;
}

/** O mínimo de uma conexão que as regras leem. */
export interface GraphEdge {
  readonly id: string;
  readonly source: string;
  readonly target: string;
  readonly sourceHandle?: string | null;
  readonly targetHandle?: string | null;
  readonly selected?: boolean;
}

export interface Graph<
  N extends GraphNode = GraphNode,
  E extends GraphEdge = GraphEdge,
> {
  readonly nodes: readonly N[];
  readonly edges: readonly E[];
}

/** Quantas conexões o bloco aceita chegando: nenhuma, uma ou várias. */
export type InputLimit = 'none' | 'one' | 'many';

/**
 * Como o bloco sai: sem saída, por uma saída única, por um ponto por ramo, pelos desfechos de uma espera (evento
 * recebido e, com prazo, prazo expirado), pelos pareceres de uma aprovação (aprovado e rejeitado) ou pelas passagens
 * de um Laço (repetir e limite atingido).
 */
export type OutputMode =
  | 'none'
  | 'single'
  | 'branches'
  | 'events'
  | 'verdicts'
  | 'passes';

export type BlockCategory =
  | 'events'
  | 'activities'
  | 'gateways'
  | 'data'
  | 'notes';

export interface BlockSpec {
  readonly kind: BlockKind;
  readonly label: string;
  readonly hint: string;
  readonly category: BlockCategory;
  readonly input: InputLimit;
  readonly output: OutputMode;
  /** `many` quando a saída única leva a vários blocos; sem ele, cada ponto de saída aceita uma ligação só. */
  readonly outputLimit?: 'many';
  /** Só no catálogo lido do serviço, e só nos blocos que lançam ou capturam definições de evento. */
  readonly event?: EventCapability;
}

/** Id do ponto de entrada de todo bloco que aceita conexão. */
export const INPUT_HANDLE = 'in';
/** Id do ponto de saída dos blocos de saída única. */
export const OUTPUT_HANDLE = 'out';
