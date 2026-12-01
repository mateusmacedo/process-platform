import { readFileSync, writeFileSync } from 'node:fs';
import { contractProjectFile } from '@/shared/process/contract-project-file';
import {
  BLOCK_SPECS,
  type BlockKind,
  type Graph,
  kindOf,
} from '../model/blocks';
import { laneIssues, type ProcessDocument } from '../model/document';
import { findIssues } from '../model/validation';
import {
  DEMO_PROCESSES,
  demoCatalog,
  demoDefinitionDocuments,
} from './demo-definitions';

// NOTE: os dados iniciais ficam no projeto do contrato, que os valida contra os schemas do `openapi.yaml`.
const SEED_FILE = contractProjectFile('seed/process-definitions.json');

const HOW_TO_UPDATE = [
  'O apps/frontend/backoffice-mock/seed/process-definitions.json não é mais o que os processos de demonstração geram.',
  'Regrave os processos, depois os quadros (que leem os roteiros deste arquivo), formate e gere o ambiente do mock:',
  "  UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/processos/demo/demo-definitions.spec.ts'",
  "  UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/quadro/demo/demo-boards.spec.ts'",
  '  pnpm exec biome format --write apps/frontend/backoffice-mock/seed',
  '  pnpm nx run backoffice-mock:generate-environment',
].join('\n');

interface NamedDrawing {
  readonly name: string;
  readonly drawing: ProcessDocument;
}

function publishedDrawings(): readonly NamedDrawing[] {
  const drawings: NamedDrawing[] = [];
  for (const process of DEMO_PROCESSES) {
    for (const [index, version] of process.versions.entries()) {
      const name = `${process.name}, versão ${index + 1}`;
      drawings.push({ name, drawing: version.drawing });
    }
  }
  return drawings;
}

/** Erros e avisos do desenho inteiro, como o editor os mostraria. */
function issuesOf(drawing: ProcessDocument): readonly string[] {
  const issues = [...laneIssues(drawing.lanes), ...findIssues(drawing.graph)];
  return issues.map((issue) => `${issue.severity}: ${issue.message}`);
}

interface CollectKindsParams {
  readonly graph: Graph;
  /** Onde os tipos encontrados entram, inclusive os de dentro dos subprocessos. */
  readonly kinds: Set<BlockKind>;
}

function collectKinds({ graph, kinds }: CollectKindsParams): void {
  for (const node of graph.nodes) {
    kinds.add(kindOf(node));
    if (node.data.process !== undefined) {
      collectKinds({ graph: node.data.process, kinds });
    }
  }
}

/** A lista gravada; `null` enquanto o arquivo não existe. */
function readSeed(): unknown {
  try {
    return JSON.parse(readFileSync(SEED_FILE, 'utf8'));
  } catch {
    // WHY: sem o arquivo, o teste falha com a instrução de como gravar, e não com o erro de leitura.
    return null;
  }
}

describe('processos de demonstração', () => {
  it.each(publishedDrawings())(
    '$name abre no editor sem erro nem aviso',
    ({ drawing }) => {
      expect(issuesOf(drawing)).toEqual([]);
    },
  );

  it('usam, juntos, todos os tipos de bloco do editor', () => {
    const kinds = new Set<BlockKind>();
    for (const { drawing } of publishedDrawings()) {
      collectKinds({ graph: drawing.graph, kinds });
    }

    const unused = BLOCK_SPECS.map((spec) => spec.kind).filter(
      (kind) => !kinds.has(kind),
    );

    expect(unused).toEqual([]);
  });

  it('entram no catálogo na ordem dos dados iniciais, com as versões publicadas', () => {
    const summary = demoCatalog().definitions.map((definition) => ({
      id: definition.id,
      name: definition.name,
      versions: definition.versions.length,
    }));

    expect(summary).toEqual([
      { id: 'process-1', name: 'Pedido de compra', versions: 2 },
      { id: 'process-2', name: 'Admissão de colaborador', versions: 1 },
      { id: 'process-3', name: 'Reclamação de cliente', versions: 1 },
      { id: 'process-4', name: 'Relatório mensal de compras', versions: 1 },
      { id: 'process-5', name: 'Desligamento de colaborador', versions: 1 },
    ]);
  });

  it('são os dados iniciais gravados no projeto do contrato', () => {
    const documents = JSON.parse(JSON.stringify(demoDefinitionDocuments()));
    if (process.env.UPDATE_SAMPLES === '1') {
      writeFileSync(SEED_FILE, `${JSON.stringify(documents, null, 2)}\n`);
    }

    expect(readSeed(), HOW_TO_UPDATE).toEqual(documents);
  });
});
