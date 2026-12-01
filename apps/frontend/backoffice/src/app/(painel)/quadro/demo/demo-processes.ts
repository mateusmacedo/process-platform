import { readFileSync } from 'node:fs';
import type { ProcessDefinitionDocument } from '@/shared/api/contract';
import type { ProcessDefinition } from '@/shared/process/catalog';
import { readDefinition } from '@/shared/process/definition-documents';
import type { BoardProcess } from '../model/board';
import { contractProjectFile } from '../model/contract-project-file';

// WHY: o quadro não importa o editor de processos, então os roteiros vêm do arquivo de dados iniciais, que é o que o
// editor publicou; assim o card de demonstração executa exatamente a versão que o catálogo mostra.
const DEFINITIONS_FILE = contractProjectFile('seed/process-definitions.json');

export const PURCHASE_ID = 'process-1';
export const ONBOARDING_ID = 'process-2';
export const COMPLAINT_ID = 'process-3';
export const REPORT_ID = 'process-4';
export const OFFBOARDING_ID = 'process-5';

function readDefinitions(): readonly ProcessDefinition[] {
  const documents = JSON.parse(
    readFileSync(DEFINITIONS_FILE, 'utf8'),
  ) as readonly ProcessDefinitionDocument[];
  const definitions: ProcessDefinition[] = [];
  for (const document of documents) {
    const definition = readDefinition(document);
    if (definition === null) {
      throw new Error(`O painel não leu o processo ${document.id}.`);
    }
    definitions.push(definition);
  }
  return definitions;
}

/** Todas as versões publicadas dos processos dos dados iniciais, da mais antiga para a mais nova de cada um. */
export function allPublishedProcesses(): readonly BoardProcess[] {
  const processes: BoardProcess[] = [];
  for (const definition of readDefinitions()) {
    for (const published of definition.versions) {
      processes.push({
        definitionId: definition.id,
        version: published.version,
        name: definition.name,
        plan: published.plan,
      });
    }
  }
  return processes;
}

export interface PublishedProcessParams {
  readonly definitionId: string;
  /** Versão publicada; sem ela, a mais recente. */
  readonly version?: number;
}

/** Versão publicada de um processo dos dados iniciais, com o roteiro que o quadro guarda congelado. */
export function publishedProcess(params: PublishedProcessParams): BoardProcess {
  const { definitionId } = params;
  const definition = readDefinitions().find((item) => item.id === definitionId);
  if (definition === undefined) {
    throw new Error(`Os dados iniciais não têm o processo ${definitionId}.`);
  }
  const wanted = params.version ?? definition.versions.length;
  const published = definition.versions.find((item) => item.version === wanted);
  if (published === undefined) {
    throw new Error(`${definition.name} não tem a versão ${wanted}.`);
  }
  return {
    definitionId,
    version: published.version,
    name: definition.name,
    plan: published.plan,
  };
}
