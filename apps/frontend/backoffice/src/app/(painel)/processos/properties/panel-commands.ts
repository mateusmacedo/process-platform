import type { FieldType } from '@/shared/process/fields';
import type { NewDeclarationChange } from '../declaration-commands';
import type { BlockData, Branch } from '../model/blocks';
import type { DataUse } from '../model/data-links';
import type { MappingList, MappingPatch } from '../model/data-mappings';
import type { ProcessIssue } from '../model/issues';
import type { PinnedKey, StepFieldPatch } from '../model/step-fields';
import type {
  ConvertChange,
  MoveLaneChange,
  MoveToLaneChange,
  RenameLaneChange,
  ResizeLaneChange,
} from '../structure-commands';
import type { AnchorCommands } from './edge-anchor-fields';

export interface UpdateBlockChange {
  readonly nodeId: string;
  readonly patch: Partial<BlockData>;
  /**
   * O que está sendo digitado, para o desfazer juntar só a digitação dele; `null` grava um passo próprio. Sem valor,
   * junta as mudanças seguidas nos mesmos campos.
   */
  readonly typing?: string | null;
}

export interface RenameBranchChange {
  readonly nodeId: string;
  readonly branchId: string;
  readonly label: string;
}

export interface UpdateBranchChange {
  readonly nodeId: string;
  readonly branchId: string;
  readonly patch: Partial<Omit<Branch, 'id'>>;
}

export interface SetDefaultBranchChange {
  readonly nodeId: string;
  readonly branchId: string | undefined;
}

export interface RemoveBranchChange {
  readonly nodeId: string;
  readonly branchId: string;
}

export interface InsertStepFieldChange {
  readonly nodeId: string;
  readonly type: FieldType;
  /** Posição do campo novo, a partir de 0. */
  readonly index: number;
}

export interface MoveStepFieldChange {
  readonly nodeId: string;
  readonly fieldId: string;
  /** Posição do campo depois do movimento, a partir de 0. */
  readonly toIndex: number;
}

export interface UpdateStepFieldChange {
  readonly nodeId: string;
  readonly fieldId: string;
  readonly patch: StepFieldPatch;
  /** Chave a gravar no campo que a regra nova passa a citar. */
  readonly pinned?: PinnedKey;
  /** Escolha feita num menu: um passo do desfazer só dela, sem se juntar à anterior. */
  readonly discrete?: boolean;
  /** O que junta mudanças seguidas num passo só; sem ele, as propriedades do `patch`. */
  readonly mergeKey?: string;
}

export interface RemoveStepFieldChange {
  readonly nodeId: string;
  readonly fieldId: string;
}

interface MappingChange {
  readonly nodeId: string;
  readonly list: MappingList;
}

export interface AddMappingChange extends MappingChange {
  /** A chave já escolhida, como a de uma entrada que a versão chamada lê. */
  readonly key?: string;
}

export interface UpdateMappingChange extends MappingChange {
  readonly mappingId: string;
  readonly patch: MappingPatch;
}

export interface RemoveMappingChange extends MappingChange {
  readonly mappingId: string;
}

export interface SetActivityInputChange {
  readonly nodeId: string;
  /** O nome do campo no esquema da entrada da atividade. */
  readonly key: string;
  readonly expression: string;
}

export interface UpdateEdgeLabelChange {
  readonly edgeId: string;
  readonly label: string;
}

/** Ligar uma etapa a um objeto de dados, sem arrastar a linha. */
export interface LinkDataChange {
  readonly objectId: string;
  readonly stepId: string;
  readonly use: DataUse;
}

export interface LaneCommands {
  readonly addLane: () => void;
  readonly renameLane: (change: RenameLaneChange) => void;
  readonly moveLane: (change: MoveLaneChange) => void;
  readonly resizeLane: (change: ResizeLaneChange) => void;
}

/** O que o construtor de formulário pede ao editor, sobre os campos de um bloco. */
export interface StepFieldCommands {
  /** Id novo para um subcampo, que quem cria precisa conhecer antes da mudança. */
  readonly createFieldId: () => string;
  /** Cria o campo e devolve o id dele. */
  readonly insertStepField: (change: InsertStepFieldChange) => string;
  readonly moveStepField: (change: MoveStepFieldChange) => void;
  readonly updateStepField: (change: UpdateStepFieldChange) => void;
  readonly removeStepField: (change: RemoveStepFieldChange) => void;
}

/** O que o painel de propriedades pede ao editor; o estado do `useProcessEditor` já tem esse formato. */
export interface PanelCommands
  extends Pick<StepFieldCommands, 'updateStepField'>,
    AnchorCommands {
  readonly updateBlock: (change: UpdateBlockChange) => void;
  readonly addBranch: (nodeId: string) => void;
  readonly renameBranch: (change: RenameBranchChange) => void;
  readonly updateBranch: (change: UpdateBranchChange) => void;
  readonly setDefaultBranch: (change: SetDefaultBranchChange) => void;
  readonly removeBranch: (change: RemoveBranchChange) => void;
  /** Abre o construtor do formulário do bloco. */
  readonly openFormBuilder: (nodeId: string) => void;
  /** Entrada ou saída de dados nova no fim da lista do subprocesso. */
  readonly addMapping: (change: AddMappingChange) => void;
  readonly updateMapping: (change: UpdateMappingChange) => void;
  readonly removeMapping: (change: RemoveMappingChange) => void;
  /** A expressão de um campo da entrada da atividade; em branco, o campo sai da lista. */
  readonly setActivityInput: (change: SetActivityInputChange) => void;
  readonly updateEdgeLabel: (change: UpdateEdgeLabelChange) => void;
  readonly linkData: (change: LinkDataChange) => void;
  /** Desfaz a ligação de dados, pelo id dela. */
  readonly unlinkData: (edgeId: string) => void;
  readonly duplicateSelected: () => void;
  readonly deleteSelected: () => void;
  readonly convert: (change: ConvertChange) => void;
  readonly addException: (taskId: string) => void;
  readonly moveToLane: (change: MoveToLaneChange) => void;
  readonly openSubprocess: (nodeId: string) => void;
  readonly requestInsertOnEdge: (edgeId: string) => void;
  /** Seleciona e enquadra o elemento do problema. */
  readonly focusIssue: (issue: ProcessIssue) => void;
  /** Seleciona e enquadra o bloco, como a etapa a que uma exceção está presa. */
  readonly focusBlock: (nodeId: string) => void;
  /** Id novo para uma definição de evento ou uma expressão da carga. */
  readonly createId: () => string;
  /** Cria um erro do processo e o escolhe na definição do bloco, num passo só. */
  readonly createDeclarationFor: (change: NewDeclarationChange) => void;
}

/** A parte dos comandos que o editor de entradas e saídas de dados usa. */
export type MappingCommands = Pick<
  PanelCommands,
  'addMapping' | 'updateMapping' | 'removeMapping'
>;

/** A parte dos comandos que a escolha da atividade, da conexão e das entradas usa. */
export type ActivityCommands = Pick<
  PanelCommands,
  'updateBlock' | 'setActivityInput'
>;
