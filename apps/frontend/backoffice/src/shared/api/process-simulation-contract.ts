import type { CollectionItem } from '@/shared/process/collection-item';
import type { FieldValues, StepField } from '@/shared/process/fields';
import type { StepInstance } from '@/shared/process/step-instance';
import type { StepProgress, StepState } from '@/shared/process/step-marks';
import type { UnknownRecord } from '@/shared/process/stored-values';
import type { ProcessDocumentPayload } from './process-contract';
import type {
  BoundaryTrailEffect,
  OpenBoundaryTimer,
} from './process-simulation-boundary-contract';
import type { ErrorEffect } from './process-simulation-error-contract';
import type { EventTrailEffect } from './process-simulation-event-contract';
import type {
  FlowTimer,
  ScopeTerminatedEffect,
} from './process-simulation-flow-contract';
import type { RepetitionTrailEffect } from './process-simulation-repetition-contract';
import type {
  SimulationStart,
  StartTrailEffect,
} from './process-simulation-start-contract';
import type {
  TaskCandidate,
  TaskCandidateKind,
} from './task-candidates-contract';

/** Dados de exemplo: por etapa (o endereço dela) e por campo (o id), o valor que preenche o que a resposta não traz. */
export type SimulationInput = Readonly<Record<string, FieldValues>>;

interface AnswerOnStep {
  /** O endereço da etapa: o id do bloco na raiz; dentro de subprocesso, os ids separados por `/`. */
  readonly step: string;
  /** A ficha que a resposta mira; sem ela, vale a mais antiga parada na etapa. */
  readonly token?: string;
}

/** Concluir a etapa, com os valores dos campos e a observação. */
export interface CompleteAnswer extends AnswerOnStep {
  readonly type: 'complete';
  readonly values?: FieldValues;
  readonly note?: string;
}

/** Escolher por onde seguir: as saídas, pelo id. */
export interface ChooseAnswer extends AnswerOnStep {
  readonly type: 'choose';
  readonly exits: readonly string[];
  readonly values?: FieldValues;
  readonly note?: string;
}

/** Acionar uma exceção presa à etapa. */
export interface RaiseAnswer extends AnswerOnStep {
  readonly type: 'raise';
  readonly exception: string;
  readonly note?: string;
}

/** O resultado da atividade que a etapa automatizada espera. */
export interface ActivityResultAnswer extends AnswerOnStep {
  readonly type: 'activity-result';
  readonly values?: FieldValues;
}

/** O prazo da etapa venceu; sem a exceção, vale a que um relógio dispararia primeiro. */
export interface DeadlineAnswer extends AnswerOnStep {
  readonly type: 'deadline';
  readonly exception?: string;
}

/** A atividade que a etapa espera falhou de vez, com o código do erro e a carga dele. */
export interface ActivityFailedAnswer extends AnswerOnStep {
  readonly type: 'activity-failed';
  readonly code: string;
  /** Os campos da estrutura do erro, pelo nome. */
  readonly values?: UnknownRecord;
}

/** O que a etapa esperava chegou; vale só na espera sem mensagem declarada. */
export interface MessageAnswer extends AnswerOnStep {
  readonly type: 'message';
}

/** Uma mensagem que a etapa espera, por ela mesma ou por uma borda, chegou com os dados dela. */
export interface MessageReceivedAnswer extends AnswerOnStep {
  readonly type: 'message-received';
  /** O nome da mensagem. */
  readonly message: string;
  readonly values?: UnknownRecord;
}

/** O processo chamado pela etapa de subprocesso lançou uma escalação e segue em andamento. */
export interface ChildEscalatedAnswer extends AnswerOnStep {
  readonly type: 'child-escalated';
  readonly code: string;
  readonly values?: UnknownRecord;
}

/** Um sinal que a etapa escuta chegou. */
export interface SignalReceivedAnswer extends AnswerOnStep {
  readonly type: 'signal-received';
  readonly signal: string;
  readonly values?: UnknownRecord;
}

/** Uma ação da pessoa na simulação; o servidor não guarda estado, então cada pedido leva todas as feitas até ali. */
export type SimulationAnswer =
  | CompleteAnswer
  | ChooseAnswer
  | RaiseAnswer
  | ActivityResultAnswer
  | ActivityFailedAnswer
  | DeadlineAnswer
  | MessageAnswer
  | MessageReceivedAnswer
  | ChildEscalatedAnswer
  | SignalReceivedAnswer;

/**
 * O que a simulação recebe: o desenho em edição, os dados de exemplo e as respostas em ordem. O serviço só exige o
 * `document`; o painel manda sempre os três.
 */
export interface SimulationBody {
  readonly document: ProcessDocumentPayload;
  readonly input: SimulationInput;
  readonly answers: readonly SimulationAnswer[];
  /** O Início escolhido; sem ele, a simulação começa pelo único Início sem gatilho. */
  readonly start?: SimulationStart;
}

/** `not-started`: o desenho não começa e o motivo está nos problemas. */
export type SimulationStatus = 'not-started' | 'running' | 'completed';

/** O desfecho da execução ou de um caminho, com o rótulo para a tela. */
export interface SimulationOutcome {
  readonly kind: string;
  readonly label: string;
}

/** O que a etapa aberta espera: uma pessoa, o resultado de uma atividade, uma mensagem ou o tempo. */
export type StepWaiting = 'person' | 'activity' | 'message' | 'time';

/** Quem resolveu a etapa; `engine` é o próprio processo, na etapa que não espera ninguém, como o script. */
export type ResolvedBy =
  | 'person'
  | 'activity'
  | 'deadline'
  | 'message'
  | 'signal'
  | 'engine';

/** Uma saída seguida, com a condição que a escolheu, quando houve. */
export interface TakenExit {
  readonly id: string;
  readonly name: string;
  readonly condition: string | null;
}

/** Um valor preenchido, como a trilha o mostra. */
export interface FilledEntry {
  readonly label: string;
  readonly text: string;
}

interface EffectOnStep {
  readonly step: string;
  readonly name: string;
}

export interface StepOpenedEffect extends EffectOnStep {
  readonly type: 'step-opened';
  readonly token: string;
  readonly kind: string;
  readonly waiting: StepWaiting;
}

export interface StepResolvedEffect extends EffectOnStep {
  readonly type: 'step-resolved';
  readonly by: ResolvedBy;
  readonly exits: readonly TakenExit[];
  readonly entries: readonly FilledEntry[];
  readonly note: string | null;
}

export interface DecisionTakenEffect extends EffectOnStep {
  readonly type: 'decision-taken';
  readonly exits: readonly TakenExit[];
  /** Nenhuma condição valeu e a decisão seguiu pelo caminho padrão. */
  readonly byDefault: boolean;
}

/** A regra não decidiu e a escolha ficou com uma pessoa. */
export interface DecisionLeftToPersonEffect extends EffectOnStep {
  readonly type: 'decision-left-to-person';
  readonly reason: string;
}

export interface ExceptionRaisedEffect extends EffectOnStep {
  readonly type: 'exception-raised';
  readonly exception: string;
  readonly exceptionName: string;
  readonly interrupting: boolean;
  /** O serviço diz que uma pessoa o acionou; a simulação de um desenho antigo não diz. */
  readonly byPerson: boolean;
  readonly note: string | null;
}

export interface SubprocessEnteredEffect extends EffectOnStep {
  readonly type: 'subprocess-entered';
  readonly inputs: UnknownRecord;
}

export interface SubprocessFinishedEffect extends EffectOnStep {
  readonly type: 'subprocess-finished';
  readonly outputs: UnknownRecord;
}

export interface MilestoneReachedEffect extends EffectOnStep {
  readonly type: 'milestone-reached';
  readonly milestone: string;
}

/**
 * A ficha chegou a um Laço: a passagem que ela conta (de 1 em diante) e o máximo; `exhausted` na chegada depois do
 * máximo, quando ela segue pelo limite e o contador volta a zero.
 */
export interface LoopPassedEffect extends EffectOnStep {
  readonly type: 'loop-passed';
  readonly pass: number;
  readonly maxPasses: number;
  readonly exhausted: boolean;
}

/** O ciclo sem Laço passou do máximo de voltas, e a ficha parou na Convergência em que a volta entra. */
export interface CycleStoppedEffect extends EffectOnStep {
  readonly type: 'cycle-stopped';
  readonly maxPasses: number;
}

export interface PathEndedEffect extends EffectOnStep {
  readonly type: 'path-ended';
  readonly outcome: SimulationOutcome;
}

export interface ProcessFinishedEffect {
  readonly type: 'process-finished';
  readonly outcome: SimulationOutcome;
}

/** Um dado da etapa que não pôde ser calculado; a execução seguiu. */
export interface NodeProblemEffect extends EffectOnStep {
  readonly type: 'node-problem';
  readonly code: string;
  readonly message: string;
}

/** Um acontecimento da simulação; em ordem, os efeitos são a trilha dela. */
export type SimulationEffect =
  | StartTrailEffect
  | StepOpenedEffect
  | StepResolvedEffect
  | DecisionTakenEffect
  | DecisionLeftToPersonEffect
  | ExceptionRaisedEffect
  | SubprocessEnteredEffect
  | SubprocessFinishedEffect
  | MilestoneReachedEffect
  | LoopPassedEffect
  | CycleStoppedEffect
  | PathEndedEffect
  | ProcessFinishedEffect
  | NodeProblemEffect
  | BoundaryTrailEffect
  | ErrorEffect
  | EventTrailEffect
  | ScopeTerminatedEffect
  | RepetitionTrailEffect;

/**
 * `pending` espera uma ação, `waiting` espera os outros caminhos numa junção, `scope` é um subprocesso aberto e
 * `failed` parou num erro sem captura, que uma pessoa confirma.
 */
export type OpenState = 'pending' | 'waiting' | 'scope' | 'failed';

/** A ação que resolve a etapa: concluir ou escolher a saída. */
export type OpenResolution = 'complete' | 'choose';

export interface OpenChoice {
  readonly id: string;
  readonly name: string;
}

/** Um evento de borda que uma pessoa pode acionar; `trigger` é `error` ou, num desenho antigo, `timeout`. */
export interface OpenException {
  readonly id: string;
  readonly name: string;
  readonly trigger: string;
  readonly interrupting: boolean;
}

export interface SimulationDuration {
  readonly amount: number;
  readonly unit: string;
}

/** Os prazos da etapa, todos relativos à chegada da ficha; o que a etapa não tem fica `null`. */
export interface OpenTimes {
  readonly dueIn: SimulationDuration | null;
  readonly deadline: SimulationDuration | null;
  readonly duration: SimulationDuration | null;
  readonly until: string | null;
  /** O tempo da definição de evento; quando ele vem, a duração e a data do formato antigo ficam `null`. */
  readonly timer?: FlowTimer;
}

/**
 * Um candidato da tarefa como o desenho o escreve: a simulação não tem cartão, e o responsável dele chega pela forma,
 * sem id.
 */
export type SimulatedCandidate =
  | TaskCandidate
  | { readonly kind: 'card-assignee'; readonly id: null }
  | LookedUpCandidate;

/** Por que a regra não disse quem é: a expressão falhou, não deu um texto ou deu mais de 20. */
export type LookupProblem =
  | 'expression_failed'
  | 'invalid_result'
  | 'over_limit';

/**
 * O que a execução perguntaria ao diretório do espaço: os ids ou nomes que a regra deu e a pessoa cuja unidade recorta.
 * A simulação não faz a pergunta.
 */
export interface CandidateLookup {
  readonly values: readonly string[];
  readonly sameUnitAs: string | null;
  readonly problem: LookupProblem | null;
}

/** O candidato por regra, que só a execução acha. */
export interface LookedUpCandidate {
  readonly kind: Exclude<TaskCandidateKind, 'anyone'>;
  readonly lookup: CandidateLookup;
}

/** Uma ficha em andamento: a etapa em que ela parou e o que dá para fazer ali. */
export interface OpenStep {
  readonly token: string;
  readonly step: string;
  readonly kind: string;
  readonly name: string;
  readonly state: OpenState;
  /** O que a etapa espera; a ficha que espera numa junção não tem. */
  readonly waiting: StepWaiting | null;
  readonly resolution: OpenResolution | null;
  readonly choices: readonly OpenChoice[];
  /** A escolha aceita mais de uma saída. */
  readonly multiple: boolean;
  readonly exceptions: readonly OpenException[];
  /** Os eventos de borda de tempo armados, que vencem sozinhos e por isso ficam fora das exceções. */
  readonly boundaryTimers: readonly OpenBoundaryTimer[];
  readonly fields: readonly StepField[];
  /** Os valores com que os campos começam, pelo id do campo. */
  readonly initialValues: FieldValues;
  readonly times: OpenTimes;
  /** O item do "para cada" que a ficha resolve; sem ele, a ficha não é de um item. */
  readonly item?: CollectionItem;
  /** Quem poderia assumir a tarefa, na etapa desenhada com candidatos. */
  readonly candidates?: readonly SimulatedCandidate[];
  /** A instância que a ficha resolve, na etapa que se repete; sem ela, a etapa não se repete. */
  readonly repetition?: StepInstance;
}

/**
 * Um problema da simulação: a resposta recusada (`answer`, a partir de 0), a regra que não decidiu ou o dado que não
 * pôde ser calculado. O que não é de uma etapa fica sem `step` e sem `nodeId`.
 */
export interface SimulationIssue {
  readonly code: string;
  readonly step: string | null;
  readonly nodeId: string | null;
  readonly answer: number | null;
  readonly message: string;
}

/** O valor de uma chave de correlação no ponto em que a simulação parou. */
export interface SimulationCorrelation {
  /** O id da chave nas definições. */
  readonly key: string;
  /** A etapa que chamou o processo dono da chave; `null` quando a chave é do processo simulado. */
  readonly step: string | null;
  /** O valor de cada propriedade, pelo id dela; vazio na chave sem valor. */
  readonly values: UnknownRecord;
  /** Os nomes das propriedades que não puderam ser calculadas. */
  readonly failed: readonly string[];
}

/** Onde a simulação parou: a trilha, as etapas abertas, o estado do diagrama e os problemas por nó. */
export interface SimulationResult {
  readonly status: SimulationStatus;
  /** O desfecho, só na simulação concluída. */
  readonly outcome: SimulationOutcome | null;
  /** Quantas respostas entraram; a primeira recusada vira um problema, e as seguintes não são aplicadas. */
  readonly applied: number;
  readonly trail: readonly SimulationEffect[];
  readonly open: readonly OpenStep[];
  /** O estado de cada etapa por onde a execução passou, pelo endereço, para o diagrama. */
  readonly states: ReadonlyMap<string, StepState>;
  /** As saídas e exceções percorridas (`<endereço>:<id da saída>`), para destacar as conexões do diagrama. */
  readonly takenExits: ReadonlySet<string>;
  /** O andamento de cada Laço com contagem em curso e de cada "para cada" com itens, pelo endereço; sem ele, nenhum. */
  readonly progress?: ReadonlyMap<string, StepProgress>;
  readonly issues: readonly SimulationIssue[];
  /** As chaves de correlação que a simulação já preencheu ou não conseguiu calcular. */
  readonly correlations: readonly SimulationCorrelation[];
}
