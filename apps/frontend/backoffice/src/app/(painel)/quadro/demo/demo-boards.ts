import type { BoardDocument } from '@/shared/api/contract';
import { toBoardDocument } from '../model/board-document';
import { type NamedBoard, withDemoLinks } from './demo-links';
import { peopleBoard } from './people-board';
import { purchasesBoard } from './purchases-board';
import { supportBoard } from './support-board';

/** Um quadro de demonstração: como a API o identifica e o conteúdo dele. */
export type DemoBoard = NamedBoard;

/**
 * Quadros do back office de uma loja de móveis, ligados entre si pelas relações de `DEMO_LINKS`. O primeiro tem o id
 * do quadro que o painel abre quando o endereço não pede outro.
 */
export function demoBoards(): readonly DemoBoard[] {
  return withDemoLinks([
    { id: 'board-1', name: 'Compras', board: purchasesBoard() },
    { id: 'board-2', name: 'Pessoas', board: peopleBoard() },
    { id: 'board-3', name: 'Atendimento', board: supportBoard() },
  ]);
}

/** Os quadros de demonstração como os documentos que a API guarda, todos na primeira revisão. */
export function demoBoardDocuments(): readonly BoardDocument[] {
  const documents: BoardDocument[] = [];
  for (const { id, name, board } of demoBoards()) {
    documents.push({ ...toBoardDocument({ id, name, board }), revision: 1 });
  }
  return documents;
}
