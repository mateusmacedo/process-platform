import type { ProcessDefinitionDocument } from '@/shared/api/contract';
import { EMPTY_CATALOG, type ProcessCatalog } from '@/shared/process/catalog';
import {
  createDefinition,
  publishVersion,
} from '@/shared/process/catalog-changes';
import { definitionContent } from '@/shared/process/definition-documents';
import type { ProcessDocument } from '../model/document';
import { serializeDocument } from '../model/draft';
import { compilePlan } from '../model/plan-compile';
import {
  COMPLAINT_DESCRIPTION,
  COMPLAINT_NAME,
  complaintDrawing,
} from './customer-complaint';
import {
  OFFBOARDING_DESCRIPTION,
  OFFBOARDING_NAME,
  offboardingDrawing,
} from './employee-offboarding';
import {
  ONBOARDING_DESCRIPTION,
  ONBOARDING_NAME,
  onboardingDrawing,
} from './employee-onboarding';
import {
  REPORT_DESCRIPTION,
  REPORT_NAME,
  reportDrawing,
} from './monthly-report';
import {
  PURCHASE_DESCRIPTION,
  PURCHASE_NAME,
  purchaseDrawing,
} from './purchase-request';

export interface DemoVersion {
  readonly drawing: ProcessDocument;
  /** Quando a versão foi publicada (ISO 8601). */
  readonly publishedAt: string;
}

/** Um processo de demonstração: o que o catálogo mostra e os desenhos publicados, do mais antigo para o mais novo. */
export interface DemoProcess {
  readonly name: string;
  readonly description: string;
  /** Quando o processo foi criado (ISO 8601). */
  readonly createdAt: string;
  readonly versions: readonly DemoVersion[];
}

/**
 * Processos do back office de uma loja de móveis, na ordem em que entram no catálogo (`process-1` em diante). Juntos
 * usam todos os tipos de bloco do editor.
 */
export const DEMO_PROCESSES: readonly DemoProcess[] = [
  {
    name: PURCHASE_NAME,
    description: PURCHASE_DESCRIPTION,
    createdAt: '2026-09-01T13:00:00.000Z',
    versions: [
      {
        drawing: purchaseDrawing({ byAmount: false }),
        publishedAt: '2026-09-02T14:30:00.000Z',
      },
      {
        drawing: purchaseDrawing({ byAmount: true }),
        publishedAt: '2026-11-09T12:00:00.000Z',
      },
    ],
  },
  {
    name: ONBOARDING_NAME,
    description: ONBOARDING_DESCRIPTION,
    createdAt: '2026-10-05T13:00:00.000Z',
    versions: [
      {
        drawing: onboardingDrawing(),
        publishedAt: '2026-10-06T17:00:00.000Z',
      },
    ],
  },
  {
    name: COMPLAINT_NAME,
    description: COMPLAINT_DESCRIPTION,
    createdAt: '2026-10-19T13:00:00.000Z',
    versions: [
      {
        drawing: complaintDrawing(),
        publishedAt: '2026-10-21T15:00:00.000Z',
      },
    ],
  },
  {
    name: REPORT_NAME,
    description: REPORT_DESCRIPTION,
    createdAt: '2026-10-26T13:00:00.000Z',
    versions: [
      { drawing: reportDrawing(), publishedAt: '2026-10-27T18:00:00.000Z' },
    ],
  },
  {
    name: OFFBOARDING_NAME,
    description: OFFBOARDING_DESCRIPTION,
    createdAt: '2026-10-28T13:00:00.000Z',
    versions: [
      {
        drawing: offboardingDrawing(),
        publishedAt: '2026-10-29T17:00:00.000Z',
      },
    ],
  },
];

interface AddProcessParams {
  readonly catalog: ProcessCatalog;
  readonly process: DemoProcess;
}

/** O catálogo com o processo criado e as versões dele publicadas, como a tela faz. */
function withProcess({ catalog, process }: AddProcessParams): ProcessCatalog {
  const firstDrawing = process.versions[0]?.drawing;
  const created = createDefinition({
    catalog,
    name: process.name,
    description: process.description,
    draftText:
      firstDrawing === undefined ? undefined : serializeDocument(firstDrawing),
    at: process.createdAt,
  });
  if (!created.ok) {
    throw new Error(`${process.name}: ${created.refusal.message}`);
  }
  let current = created.catalog;
  for (const version of process.versions) {
    const published = publishVersion({
      catalog: current,
      definitionId: created.definitionId,
      documentText: serializeDocument(version.drawing),
      plan: compilePlan(version.drawing),
      at: version.publishedAt,
    });
    if (!published.ok) {
      throw new Error(`${process.name}: ${published.refusal.message}`);
    }
    current = published.catalog;
  }
  return current;
}

/** Catálogo com todos os processos de demonstração publicados. */
export function demoCatalog(): ProcessCatalog {
  let catalog = EMPTY_CATALOG;
  for (const process of DEMO_PROCESSES) {
    catalog = withProcess({ catalog, process });
  }
  return catalog;
}

/** Os processos de demonstração como os documentos que a API guarda, todos na primeira revisão. */
export function demoDefinitionDocuments(): readonly ProcessDefinitionDocument[] {
  const documents: ProcessDefinitionDocument[] = [];
  for (const definition of demoCatalog().definitions) {
    documents.push({ ...definitionContent(definition), revision: 1 });
  }
  return documents;
}
