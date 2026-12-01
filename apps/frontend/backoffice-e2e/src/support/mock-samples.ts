import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';

import type {
  BoardDocument,
  BoardSeed,
  ProcessDefinitionDocument,
  ProcessDefinitionSeed,
} from './mock-documents';

const MOCK_ROOT = join(workspaceRoot, 'apps', 'frontend', 'backoffice-mock');
// WHY: os testes partem de uma base própria, pequena e estável. Os dados iniciais do mock são de demonstração e mudam
// sem avisar os testes.
const BASELINE_ROOT = join(
  workspaceRoot,
  'apps',
  'frontend',
  'backoffice-e2e',
  'src',
  'support',
  'baseline',
);
const BASELINE_BOARDS = 'boards.json';
const BASELINE_DEFINITIONS = 'process-definitions.json';
const SAMPLE_BOARD = 'samples/board-document.json';
const SAMPLE_DEFINITION = 'samples/process-definition-document.json';

interface Identified {
  readonly id: string;
}

function isIdentified(value: unknown): value is Identified {
  return (
    typeof value === 'object' &&
    value !== null &&
    'id' in value &&
    typeof value.id === 'string'
  );
}

function readMockFile(path: string): unknown {
  return JSON.parse(readFileSync(join(MOCK_ROOT, path), 'utf8'));
}

// NOTE: as amostras do mock são conferidas contra o contrato pelos testes de `backoffice-mock`, e a base do e2e, pelo
// próprio mock quando a recebe; aqui só a identidade é conferida, e a revisão sai porque quem decide a revisão é a
// semeadura.
function seedOf<T extends Identified>(document: unknown, path: string): T {
  if (!isIdentified(document)) {
    throw new Error(`O arquivo ${path} não tem um documento com id.`);
  }
  const fields = Object.entries(document).filter(
    ([name]) => name !== 'revision',
  );
  return Object.fromEntries(fields) as T;
}

function readBaseline(path: string): readonly unknown[] {
  const documents: unknown = JSON.parse(
    readFileSync(join(BASELINE_ROOT, path), 'utf8'),
  );
  if (!Array.isArray(documents)) {
    throw new Error(`A base ${path} do e2e não é uma lista de documentos.`);
  }
  return documents;
}

function firstOf<T extends Identified>(path: string): T {
  return seedOf<T>(readBaseline(path)[0], path);
}

/** Os quadros com que todo teste começa, já com a revisão: só o `board-1`. */
export function baselineBoards(): readonly BoardDocument[] {
  return readBaseline(BASELINE_BOARDS) as readonly BoardDocument[];
}

/** Os processos com que todo teste começa, já com a revisão: só o `process-1`. */
export function baselineDefinitions(): readonly ProcessDefinitionDocument[] {
  return readBaseline(
    BASELINE_DEFINITIONS,
  ) as readonly ProcessDefinitionDocument[];
}

/** O quadro `board-1` da base do e2e: três colunas, quatro cards e três etiquetas. */
export function initialBoard(): BoardSeed {
  return firstOf<BoardSeed>(BASELINE_BOARDS);
}

/** O processo `process-1` da base do e2e: Início, Primeira etapa e Fim, publicado na versão 1. */
export function initialDefinition(): ProcessDefinitionSeed {
  return firstOf<ProcessDefinitionSeed>(BASELINE_DEFINITIONS);
}

/** O quadro da amostra do contrato (`board-sample`): pessoas, regras ligadas e um card com processo em andamento. */
export function sampleBoard(): BoardSeed {
  return seedOf<BoardSeed>(readMockFile(SAMPLE_BOARD), SAMPLE_BOARD);
}

/** O processo da amostra do contrato ("Pedido de compra", com o id `process-1`), publicado e com roteiro. */
export function sampleDefinition(): ProcessDefinitionSeed {
  return seedOf<ProcessDefinitionSeed>(
    readMockFile(SAMPLE_DEFINITION),
    SAMPLE_DEFINITION,
  );
}
