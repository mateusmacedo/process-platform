import type {
  ProcessStartRecord,
  RunTrigger,
  TaskState,
} from '../board-service/execution-port';
import type {
  InstanceRecord,
  RepetitionRecord,
  WithdrawalRecord,
} from './repetition-records';

/** Valor JSON livre, como o corpo de um fato da linha do tempo. */
export type JsonObject = Readonly<Record<string, unknown>>;

export type RunLifecycle = 'active' | 'paused' | 'cancelling' | 'closed';

export type RunWaiting =
  | 'person'
  | 'milestone'
  | 'time'
  | 'signal'
  | 'message'
  | 'incident'
  | 'child'
  | 'activity';

/** Um item do "para cada": a posição dele na lista de origem, a partir de zero, e o valor. */
export interface ItemRecord {
  readonly index: number;
  readonly value: DataItem;
}

/**
 * Uma etapa em curso da execução: a que espera uma pessoa tem a tarefa; a que espera um marco, o nome dele; a que espera
 * o tempo (`time`), um sinal (`signal`) ou uma mensagem (`message`) não tem tarefa.
 */
export interface ActivationRecord {
  readonly activationId: string;
  readonly taskId: string | null;
  /** O endereço da etapa no desenho: os ids do caminho separados por `/`, do subprocesso mais externo até ela. */
  readonly step: string;
  readonly stepName: string;
  readonly waiting: RunWaiting;
  readonly milestone: string | null;
  /** O item do "para cada" que a etapa resolve; sem ele, a etapa não é de um item. */
  readonly item?: ItemRecord;
  /** O instante em que o temporizador vence, ou em que a espera por sinal ou mensagem expira; sem ele, não há prazo. */
  readonly dueAt?: string;
  /** O evento que a espera por sinal aguarda, lido do bloco; sem ele, o bloco não define o evento. */
  readonly eventName?: string;
  /** O incidente em que a etapa parou, só em `incident`: a ativação mantém o id e perde a tarefa. */
  readonly incidentId?: string;
  /** A execução filha que a etapa espera terminar, só em `child`. */
  readonly childRunId?: string;
  /** O endereço da etapa concluída que a tarefa desfaz, só na ativação de compensação (`compensation-<n>`). */
  readonly compensationOf?: string;
  /** O título da atividade do catálogo, só em `activity`: a ativação parada no incidente o perde, como no `run`. */
  readonly activityTitle?: string;
  /**
   * A tentativa da atividade na etapa, que fecha a chave do efeito (`<workspace>/<execução>/<ativação>/<n>`): começa em 1,
   * fica na ativação parada no incidente e soma 1 a cada `retry`. Estado do motor, que o `RunActivation` não mostra.
   */
  readonly attempt?: number;
  /** A instância da etapa que se repete; sem ela, a etapa não se repete. */
  readonly repetition?: InstanceRecord;
}

/** Uma etapa concluída que tem o que desfazer se o processo for cancelado, na ordem em que concluiu. */
export interface CompensableStep {
  readonly step: string;
  readonly stepName: string;
  /** O que desfazer: o texto `compensation` do bloco, que vira a descrição da tarefa de compensação. */
  readonly description: string;
  /** Quem desfaz; `null` vale o responsável do cartão. */
  readonly assignee: AssigneeRecord | null;
}

export type InterventionKind = 'cancel' | 'pause' | 'resume';

export interface PendingRecord {
  readonly kind: InterventionKind;
  readonly requestedBy: string;
  readonly reason: string | null;
  readonly requestedAt: string;
}

export type OutcomeKind =
  | 'completed'
  | 'rejected'
  | 'cancelled'
  | 'expired'
  | 'other';

export interface OutcomeRecord {
  readonly kind: OutcomeKind;
  readonly label: string;
}

export type ClosingCause = 'completed' | 'cancelled' | 'failed' | 'migrated';

/** O Fim com término que encerrou a execução. */
export interface TerminationRecord {
  /** O endereço do Fim no desenho. */
  readonly step: string;
  readonly name: string;
}

export interface ClosingRecord {
  readonly cause: ClosingCause;
  readonly outcome: OutcomeRecord | null;
  readonly reason: string | null;
  readonly closedAt: string;
  /** A execução nova que recebeu a migração, só na execução fechada como `migrated`. */
  readonly migratedTo?: string | null;
  /** Só na execução que um Fim com término encerrou. */
  readonly termination?: TerminationRecord;
}

/** Um item da lista de valores nos dados: texto (a data como `AAAA-MM-DD`) ou número. */
export type DataItem = string | number;

/** Um dado do processo: texto, número, verdadeiro e falso ou os itens de uma lista de valores. */
export type DataValue = string | number | boolean | readonly DataItem[];

/** A referência de um arquivo enviado numa tarefa, como o `task` a põe na decisão e o `run` a guarda (ADR 0053). */
export interface FileReferenceRecord {
  readonly fileId: string;
  readonly taskId: string;
  readonly name: string;
  readonly mediaType: string;
  readonly size: number;
}

/** O arquivo enviado numa tarefa, com o conteúdo que o `task` guarda no S3. */
export interface TaskFileRecord extends FileReferenceRecord {
  readonly fieldId: string;
  readonly content: Buffer;
}

/** Uma posição do resultado do "para cada": o valor do campo naquele item, ou `null` no item que ficou sem ele. */
export type ResultItem = DataItem | boolean | FileReferenceRecord | null;

/** O que a decisão deixou num campo que não é grupo. */
export type FieldValue = DataValue | FileReferenceRecord;

/** Uma linha de um grupo nos dados, pela chave de cada subcampo. */
export type DataRow = Readonly<Record<string, DataValue | FileReferenceRecord>>;

/**
 * O que uma etapa deixou num dado: o valor de um campo, a referência de um arquivo, as linhas de um grupo, no "para
 * cada", a lista dos valores do campo em cada item ou, na carga de uma mensagem, o objeto e a lista de objetos.
 */
export type StepValue =
  | DataValue
  | FileReferenceRecord
  | readonly DataRow[]
  | readonly ResultItem[]
  | JsonObject
  | readonly JsonObject[];

/** O valor com que um campo começa, como o `task` o devolve: o texto, a marca ou as linhas da lista de valores. */
export type InitialValue = string | boolean | readonly string[];

/**
 * O que uma etapa deixou para as seguintes, como o `run` devolve em `data`: os valores pela chave do dado (a sugerida
 * pelo nome do campo, porque nenhum desenho do e2e escreve a chave), o nome da saída seguida, a observação e as
 * entradas do subprocesso.
 */
export interface StepDataRecord {
  readonly values: Readonly<Record<string, StepValue>>;
  readonly exit: string | null;
  readonly note: string | null;
  readonly inputs: Readonly<Record<string, DataValue>>;
  /** As chaves dos campos guardados sem a conferência na API; ausente quando não há nenhum. */
  readonly uncheckedFields?: readonly string[];
}

/**
 * O "para cada" em curso numa etapa, como o interpretador guarda: a lista lida da fonte, o teto, o próximo item a abrir,
 * quantos terminaram e os valores de cada item concluído, pela posição e pela chave do campo.
 */
export interface CollectionRecord {
  readonly items: readonly DataItem[];
  readonly maxConcurrency: number;
  readonly next: number;
  readonly done: number;
  readonly results: readonly (Readonly<Record<string, FieldValue>> | null)[];
}

/** O andamento de um Laço (as passagens contadas e o máximo) ou de um "para cada" (os itens concluídos e o total). */
export interface ProgressRecord {
  readonly done: number;
  readonly total: number;
}

/** Um sinal que uma etapa da parada escuta, lido do bloco dela na abertura. */
export interface ListeningRecord {
  /** O endereço da etapa no desenho. */
  readonly step: string;
  /** O nome do sinal; `null` é a escuta de qualquer um. */
  readonly signalName: string | null;
  /** A borda que escuta; `null` quando quem escuta é a própria etapa. */
  readonly exception: ExceptionRecord | null;
}

/** Uma mensagem que uma etapa da parada espera, lida do bloco dela na abertura. */
export interface AwaitedMessageRecord {
  /** O endereço da etapa no desenho. */
  readonly step: string;
  readonly messageName: string;
  /** A borda que espera; `null` quando quem espera é a própria etapa. */
  readonly exception: ExceptionRecord | null;
}

/** O relógio de uma borda de tempo, que o roteiro dá porque o e2e não calcula o vencimento. */
export interface BoundaryClockRecord {
  /** O endereço da atividade em que a borda está presa: a etapa ou o bloco que a contém. */
  readonly step: string;
  /** O id da borda no desenho. */
  readonly boundary: string;
  readonly dueAt: string;
  /** O número da ocorrência que o relógio espera, só na borda que se repete. */
  readonly occurrence?: number;
  /** Quantas ocorrências a repetição tem; sem ele, ela não para sozinha. */
  readonly occurrences?: number;
}

/** O valor de uma chave de correlação da execução; a que nenhuma mensagem preencheu ainda não tem registro. */
export interface CorrelationKeyRecord {
  /** O id da chave nas definições. */
  readonly key: string;
  /** O valor de cada propriedade, pelo id dela; vazio na chave sem valor. */
  readonly values: JsonObject;
  /** Os nomes das propriedades que não puderam ser calculadas; com um, a chave está sem valor. */
  readonly missing: readonly string[];
}

/** A execução como o `run` a guarda; `stop` é a parada do roteiro em que ela está. */
export interface RunRecord {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly processName: string | null;
  readonly bindingKey: string;
  readonly bindingVersion: number;
  readonly milestones: readonly string[];
  readonly trigger: RunTrigger;
  /** O Início por onde ela começou, quando um evento o disparou ou o vínculo o escolheu. */
  readonly start?: ProcessStartRecord;
  readonly startedBy: string;
  readonly startedAt: string;
  readonly lifecycle: RunLifecycle;
  readonly activations: readonly ActivationRecord[];
  /** Os sinais que as etapas da parada escutam enquanto estão em curso; sem ele, nenhum. */
  readonly listening?: readonly ListeningRecord[];
  /** As mensagens que as etapas da parada esperam enquanto estão em curso; sem ele, nenhuma. */
  readonly awaitedMessages?: readonly AwaitedMessageRecord[];
  /** Os relógios que correm nas bordas de tempo da parada; sem ele, nenhum. */
  readonly boundaryClocks?: readonly BoundaryClockRecord[];
  /** As chaves de correlação que a execução já preencheu ou não conseguiu calcular; sem ele, nenhuma. */
  readonly correlationKeys?: readonly CorrelationKeyRecord[];
  readonly pending: PendingRecord | null;
  readonly closing: ClosingRecord | null;
  /** Os dados do processo, pelo endereço da etapa, na ordem em que as etapas os deixaram. */
  readonly data: Readonly<Record<string, StepDataRecord>>;
  readonly stop: number;
  /** A execução mãe, só na filha: ela herda o cartão e o vínculo da mãe, e o id dela é `<mãe>.<ativação>`. */
  readonly parentRunId?: string;
  /** A ativação da mãe que espera esta filha, só na filha. */
  readonly parentActivationId?: string;
  /** A execução de origem, só na execução que nasceu de uma migração. */
  readonly migratedFrom?: string;
  /** As etapas concluídas com o que desfazer, na ordem em que concluíram; no cancelamento, saem da última para a primeira. */
  readonly compensable?: readonly CompensableStep[];
  /** O andamento dos Laços que o roteiro deu na parada em curso, pelo endereço do Laço; sem ele, nenhum. */
  readonly progress?: Readonly<Record<string, ProgressRecord>>;
  /** Os "para cada" em curso, pelo endereço da etapa; sem ele, nenhum. */
  readonly collections?: Readonly<Record<string, CollectionRecord>>;
  /** As etapas que se repetem em curso, pelo endereço; sem ele, nenhuma. */
  readonly repetitions?: Readonly<Record<string, RepetitionRecord>>;
}

/** Um fato da linha do tempo da execução, no formato que o `run` devolve. */
export interface TimelineRecord {
  readonly eventId: string;
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly correlationId: string;
  readonly causationId: string;
  readonly body: JsonObject;
}

export interface OptionRecord {
  readonly id: string;
  readonly name: string;
}

export interface ExceptionRecord extends OptionRecord {
  /** A exceção que não interrompe deixa a etapa aberta, à espera da decisão dela. */
  readonly interrupting: boolean;
}

export type FieldType =
  | 'text'
  | 'long-text'
  | 'number'
  | 'date'
  | 'choice'
  | 'checkbox'
  | 'list'
  | 'group'
  | 'file';

/** O tipo dos itens de uma lista de valores. */
export type ListItemType = 'text' | 'number' | 'date';

/** Um subcampo de um grupo. */
export interface SubfieldRecord {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  readonly required: boolean;
  /** Só na lista de opções. */
  readonly options?: readonly string[];
  readonly itemType?: ListItemType;
  readonly file?: FileRulesRecord;
  readonly check?: FieldCheckRecord;
  /** Como a chave do campo: só no formulário em que algum campo tem regra. */
  readonly key?: string;
  readonly visibleWhen?: string;
}

/** O que um campo de arquivo aceita: os tipos do catálogo e o tamanho. */
export interface FileRulesRecord {
  readonly types: readonly string[];
  readonly maxBytes: number;
}

/** A conferência do valor numa API, pela conexão HTTP do workspace (ADR 0054). */
export interface FieldCheckRecord {
  readonly connectionId: string;
  readonly path: string;
  readonly message: string;
  readonly whenUnavailable: 'allow' | 'block';
}

export interface FieldRecord {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  readonly required: boolean;
  readonly options: readonly string[];
  /** Só na lista de valores; os outros tipos não têm a chave. */
  readonly itemType?: ListItemType;
  /** Só no grupo: os subcampos que cada linha repete. */
  readonly fields?: readonly SubfieldRecord[];
  /** Só no campo de arquivo. */
  readonly file?: FileRulesRecord;
  /** Só no campo de texto que confere o valor numa API. */
  readonly check?: FieldCheckRecord;
  /** A chave do campo, só no formulário em que algum campo tem regra de exibição. */
  readonly key?: string;
  /** A regra de exibição do campo, só no campo que tem uma. */
  readonly visibleWhen?: string;
}

export type DecisionAction = 'complete' | 'choose' | 'raise';

export interface DecisionRecord {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: JsonObject;
  readonly note: string | null;
  readonly exception: string | null;
  readonly decidedBy: string;
  readonly decidedAt: string;
  /** Os campos concluídos sem a conferência por API; ausente quando todos foram conferidos. */
  readonly uncheckedFields?: readonly string[];
}

/** O formulário da etapa, tirado do bloco do desenho da versão: como a pessoa a resolve. */
export interface StepFormRecord {
  readonly stepName: string;
  readonly nodeKind: string;
  readonly resolution: 'complete' | 'choose';
  readonly choices: readonly OptionRecord[];
  readonly exceptions: readonly ExceptionRecord[];
  readonly fields: readonly FieldRecord[];
}

/**
 * Quem responde pela tarefa, como o `task` o devolve: uma pessoa (`person`, pelo id interno), um papel do workspace
 * (`role`, pelo id do papel) ou qualquer membro com a permissão (`anyone`, sem `id`).
 */
export type AssigneeRecord =
  | { readonly kind: 'person' | 'role'; readonly id: string }
  | { readonly kind: 'anyone'; readonly id: null };

/** Um agrupamento do diretório do workspace que responde por uma tarefa: o tipo (grupo, cargo ou unidade) e o id. */
export interface GroupCandidateRecord {
  readonly kind: 'group' | 'position' | 'unit';
  readonly id: string;
}

/** Um candidato da tarefa: uma pessoa, um papel, qualquer membro ou um agrupamento do diretório do workspace. */
export type CandidateRecord = AssigneeRecord | GroupCandidateRecord;

/** Quem assumiu a tarefa e quando. */
export interface ClaimRecord {
  readonly personId: string;
  readonly claimedAt: string;
}

/** A tarefa humana como o `task` a guarda. */
export interface TaskRecord extends StepFormRecord {
  readonly taskId: string;
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly step: string;
  readonly state: TaskState;
  /** Os valores com que os campos começam, pelo id do campo: os que o roteiro diz que o interpretador calcularia. */
  readonly initialValues: Readonly<Record<string, InitialValue>>;
  readonly decision: DecisionRecord | null;
  readonly openedAt: string;
  readonly rejection: string | null;
  /** O responsável com que o `run` despachou a tarefa; é a ele que a etapa volta quando o `run` a reabre. */
  readonly assignee: AssigneeRecord;
  /** Quem pode assumir a tarefa agora, na ordem da chave; nasce só com o responsável do despacho. */
  readonly candidates: readonly CandidateRecord[];
  /** A prioridade, de 0, a mais alta, a 10; nasce 5. */
  readonly priority: number;
  readonly claim: ClaimRecord | null;
  /** A revisão que a devolução, a reatribuição e a prioridade conferem no `If-Match`; a tarefa nova nasce em `1`. */
  readonly revision?: number;
  /** O instante em que a tarefa vence; `null` sem prazo. */
  readonly dueAt: string | null;
  /** O que a tarefa pede em texto, como o "o que desfazer" da compensação; sem ele, a tarefa não tem descrição. */
  readonly description?: string;
  /** Como fazer a atividade avulsa, escrito por quem a pediu; na etapa do desenho, as instruções saem do bloco. */
  readonly instructions?: string;
  /** O item do "para cada" que a tarefa resolve; sem ele, a tarefa não é de um item. */
  readonly item?: ItemRecord;
  /** A instância da etapa que se repete; sem ela, a etapa não se repete. */
  readonly repetition?: InstanceRecord;
  /** Por que o processo retirou a tarefa, só na instância que a condição de conclusão dispensou. */
  readonly withdrawal?: WithdrawalRecord;
}

export type IncidentCause =
  | 'task-expired'
  | 'capacity-expired'
  | 'child-failed'
  | 'activity-failed'
  | 'uncertain-effect'
  | 'unhandled-error'
  | 'cycle-limit'
  | 'repetition-input';

/** As origens que vêm da atividade automática, que o worker executa. */
export type ActivityIncidentCause = Extract<
  IncidentCause,
  'activity-failed' | 'uncertain-effect'
>;

/**
 * Por que a atividade parou, como o worker informa: o código (`secret_missing`, `timeout`; `null` no efeito incerto que
 * o worker informa sem código) e a mensagem, já escrita para a tela.
 */
export interface IncidentDetailRecord {
  readonly code: string | null;
  readonly message: string;
}

export type IncidentState = 'open' | 'resolved' | 'closed';

export type ResolutionKind = 'retry' | 'skip' | 'confirm' | 'reassign' | 'fail';

/**
 * A etapa que parou e espera uma pessoa resolver, como o `run` a guarda: de onde veio, e o formulário da tarefa
 * vencida (`resolution`, `choices`, `fields` e `initialValues`), que o incidente de marco não tem.
 */
export interface IncidentRecord {
  readonly incidentId: string;
  readonly runId: string;
  /** A ativação que parou; no `run`, ela vira a ativação `incident` com este incidente. */
  readonly activationId: string;
  readonly step: string;
  readonly stepName: string;
  readonly cause: IncidentCause;
  readonly state: IncidentState;
  readonly openedAt: string;
  /** O marco que esperava vaga, só em `capacity-expired`. */
  readonly milestone: string | null;
  /** A tarefa vencida, que o `retry` e o `reassign` reabrem; `null` no incidente de marco. */
  readonly taskId: string | null;
  readonly resolution: 'complete' | 'choose' | null;
  readonly choices: readonly OptionRecord[];
  readonly fields: readonly FieldRecord[];
  readonly initialValues: Readonly<Record<string, InitialValue>>;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly processName: string | null;
  /** O motivo da parada da atividade e do erro sem captura; `null` nas outras origens. */
  readonly detail: IncidentDetailRecord | null;
  /** O efeito incerto de uma versão com eventos de erro, que a pessoa pode registrar como falha. */
  readonly acceptsFailure?: boolean;
  /** A instância da etapa que se repete, só na intervenção de uma delas. */
  readonly repetition?: InstanceRecord;
}
