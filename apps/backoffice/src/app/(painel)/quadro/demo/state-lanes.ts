import type { BoardRules } from '../model/board';

/** Uma coluna dos quadros de demonstração, ainda sem cards. */
export interface StateLane {
  readonly id: string;
  readonly title: string;
}

/**
 * Colunas dos quadros de demonstração, iguais nos três. Elas dizem o estado do trabalho de quem cuida do card, e não a
 * fase de um processo: por isso o mesmo quadro recebe cards de processos diferentes e cards sem processo. Onde o
 * processo está fica no selo e no painel do card.
 */
export const STATE_LANES = {
  /** Ninguém começou: o card acabou de chegar ou está bloqueado por outro. */
  todo: { id: 'todo', title: 'A fazer' },
  /** A equipe do quadro tem o que fazer no card agora. */
  doing: { id: 'doing', title: 'Em andamento' },
  /** O card espera alguém de fora da equipe, um prazo ou outro card. */
  waiting: { id: 'waiting', title: 'Aguardando' },
  done: { id: 'done', title: 'Concluído' },
} as const satisfies Readonly<Record<string, StateLane>>;

/** Regras ligadas nos quadros de demonstração: todas. */
export const STATE_RULES: BoardRules = {
  parentWaitsChildren: true,
  parentFollowsChildren: true,
  doneWaitsProcess: true,
  processEndMovesCard: true,
  doneWaitsBlockers: true,
  childInherits: true,
};
