import { readFileSync, writeFileSync } from 'node:fs';
import type { ProcessPlan } from '@/shared/process/plan';
import { allCards, type Board, type BoardCard } from '../model/board';
import { contractProjectFile } from '../model/contract-project-file';
import { demoBoardDocuments, demoBoards } from './demo-boards';
import { withDemoLinks } from './demo-links';
import { allPublishedProcesses } from './demo-processes';

// NOTE: os dados iniciais ficam no projeto do contrato, que os valida contra os schemas do `openapi.yaml`.
const SEED_FILE = contractProjectFile('seed/boards.json');

const HOW_TO_UPDATE = [
  'O apps/frontend/backoffice-mock/seed/boards.json não é mais o que os quadros de demonstração geram.',
  'Regrave os quadros, formate e gere o ambiente do mock:',
  "  UPDATE_SAMPLES=1 pnpm nx test backoffice --skip-nx-cache -- 'src/app/(painel)/quadro/demo/demo-boards.spec.ts'",
  '  pnpm exec biome format --write apps/frontend/backoffice-mock/seed',
  '  pnpm nx run backoffice-mock:generate-environment',
  'Se o que mudou foi um processo, regrave antes os processos (demo-definitions.spec.ts), de onde vêm os roteiros.',
].join('\n');

/** Onde o card está no processo dele, em uma linha. */
function situationOf(card: BoardCard): string {
  const run = card.process;
  if (run === undefined) {
    return `${card.title}: sem processo`;
  }
  const process = `${run.name} v${run.version}`;
  if (run.status !== 'running') {
    return `${card.title}: ${process}, ${run.outcome?.label ?? run.status}`;
  }
  const places = run.tokens.map((token) => token.stepRef).join(', ');
  return `${card.title}: ${process}, em ${places}`;
}

interface LaneSituation {
  readonly lane: string;
  readonly cards: readonly string[];
}

function situationsOf(board: Board): readonly LaneSituation[] {
  return board.lanes.map((lane) => ({
    lane: lane.title,
    cards: lane.cards.map(situationOf),
  }));
}

function boardNamed(name: string): Board {
  const found = demoBoards().find((item) => item.name === name);
  if (found === undefined) {
    throw new Error(`Não há quadro de demonstração chamado ${name}.`);
  }
  return found.board;
}

interface ExitsOfParams {
  readonly plan: ProcessPlan;
  /** Endereço do subprocesso de onde as etapas vêm, com a barra no fim; vazio na raiz. */
  readonly prefix: string;
  /** Onde entram as saídas e as exceções, como `etapa:saída`, e a etapa de cada uma. */
  readonly ways: Map<string, string>;
}

function collectWays({ plan, prefix, ways }: ExitsOfParams): void {
  for (const step of plan.steps) {
    const ref = `${prefix}${step.id}`;
    for (const way of [...step.exits, ...(step.events ?? [])]) {
      ways.set(`${ref}:${way.id}`, ref);
    }
    if (step.inner !== undefined) {
      collectWays({ plan: step.inner, prefix: `${ref}/`, ways });
    }
  }
}

/**
 * Caminhos de cada versão publicada que nenhum card representa. Um caminho tem card quando algum já passou por ele
 * ou está parado na etapa de onde ele sai.
 */
function waysWithoutCard(): readonly string[] {
  const passed = new Set<string>();
  const waitingAt = new Set<string>();
  for (const { board } of demoBoards()) {
    for (const card of allCards(board.lanes)) {
      const run = card.process;
      if (run === undefined) {
        continue;
      }
      const key = `${run.definitionId}@${run.version}`;
      for (const exit of run.takenExits) {
        passed.add(`${key} ${exit}`);
      }
      for (const token of run.tokens) {
        waitingAt.add(`${key} ${token.stepRef}`);
      }
    }
  }
  const missing: string[] = [];
  for (const process of allPublishedProcesses()) {
    const key = `${process.definitionId}@${process.version}`;
    const ways = new Map<string, string>();
    collectWays({ plan: process.plan, prefix: '', ways });
    for (const [way, stepRef] of ways) {
      const represented =
        passed.has(`${key} ${way}`) || waitingAt.has(`${key} ${stepRef}`);
      if (!represented) {
        missing.push(`${process.name} v${process.version}: ${way}`);
      }
    }
  }
  return missing;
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

describe('quadros de demonstração', () => {
  it('Compras tem pedidos em pontos diferentes do processo e trabalho sem processo', () => {
    expect(situationsOf(boardNamed('Compras'))).toEqual([
      {
        lane: 'A fazer',
        cards: ['Trocar o fornecedor de embalagens: sem processo'],
      },
      {
        lane: 'Em andamento',
        cards: [
          'Renegociar o frete com a transportadora: sem processo',
          'Cadeiras ergonômicas para o escritório: Pedido de compra v2, em quotes, join',
          'Licenças do editor de imagens: Pedido de compra v2, em payment, payment/pay-check',
          'Estantes porta-paletes para o depósito: Pedido de compra v2, em register-asset',
          'Pedir três cotações: sem processo',
        ],
      },
      {
        lane: 'Aguardando',
        cards: [
          'Notebooks para as novas contratações: Pedido de compra v2, em approve',
        ],
      },
      {
        lane: 'Concluído',
        cards: [
          'Uniformes e crachás da loja e do depósito: Pedido de compra v1, Concluído',
          'Relatório de compras de outubro: Relatório mensal de compras v1, Concluído',
          'Tablets para registrar a entrega: Pedido de compra v1, Recusado',
          'Caminhão próprio para entregas: Pedido de compra v2, Recusado',
          'Notebook do analista financeiro: Pedido de compra v2, Concluído',
          'Impressão do termo de recebimento de equipamento: Pedido de compra v2, Concluído',
        ],
      },
    ]);
  });

  it('Pessoas tem admissões e desligamentos em pontos diferentes dos processos', () => {
    expect(situationsOf(boardNamed('Pessoas'))).toEqual([
      {
        lane: 'A fazer',
        cards: [
          'Admissão: Otávio Reis, conferente do depósito: Admissão de colaborador v1, em register',
        ],
      },
      {
        lane: 'Em andamento',
        cards: [
          'Admissão: Marina Duarte, designer de interiores: Admissão de colaborador v1, em ship, ready',
          'Atualizar o guia de boas-vindas: sem processo',
          'Desligamento: Sônia Barros, atendente: Desligamento de colaborador v1, em revoke, collect, join',
        ],
      },
      {
        lane: 'Aguardando',
        cards: [
          'Admissão: Rafael Teixeira, analista financeiro: Admissão de colaborador v1, em first-week',
          'Despachar o notebook: sem processo',
        ],
      },
      {
        lane: 'Concluído',
        cards: [
          'Admissão: Lívia Campos, vendedora: Admissão de colaborador v1, Concluído',
          'Desligamento: Paulo Mendes, vendedor: Desligamento de colaborador v1, Concluído',
        ],
      },
    ]);
  });

  it('Atendimento tem uma reclamação em cada desfecho ou ponto de parada', () => {
    expect(situationsOf(boardNamed('Atendimento'))).toEqual([
      {
        lane: 'A fazer',
        cards: [
          'Atualizar as respostas prontas sobre prazo de entrega: sem processo',
        ],
      },
      {
        lane: 'Em andamento',
        cards: [
          'Guarda-roupa entregue com dez dias de atraso: Reclamação de cliente v1, em refund-by-hand',
        ],
      },
      {
        lane: 'Aguardando',
        cards: [
          'Mesa de jantar entregue com o tampo riscado: Reclamação de cliente v1, em answer',
          'Cobrança em duplicidade no cartão: Reclamação de cliente v1, em approve',
        ],
      },
      {
        lane: 'Concluído',
        cards: [
          'Cadeira entregue com o pé solto: Reclamação de cliente v1, Concluído',
          'Sofá chegou em cor diferente da pedida: Reclamação de cliente v1, Expirado',
          'Frete cobrado em pedido com frete grátis: Reclamação de cliente v1, Recusado',
          'Poltrona com o tecido desbotado: Reclamação de cliente v1, Recusado',
        ],
      },
    ]);
  });

  it('os três quadros têm as mesmas colunas, que dizem o estado do trabalho e não a fase de um processo', () => {
    const lanes = demoBoards().map(({ board }) =>
      board.lanes.map((lane) => lane.title),
    );
    const states = ['A fazer', 'Em andamento', 'Aguardando', 'Concluído'];

    expect(lanes).toEqual([states, states, states]);
  });

  it('os dados de uma etapa chegam às seguintes: a regra de alçada e o subprocesso de pagamento', () => {
    const cards = allCards(boardNamed('Compras').lanes);
    const notebooks = cards.find((card) => card.id === 'card-1');
    const licenses = cards.find((card) => card.id === 'card-3');

    expect(notebooks?.process?.data?.threshold?.exit).toBe('Sim');
    expect(licenses?.process?.data?.threshold?.exit).toBe('Não');
    expect(licenses?.process?.data?.payment?.inputs).toEqual({
      fornecedor: 'Revenda Pixel',
      valor: 4500,
    });
  });

  it('só o bem patrimonial passa pelo registro, e o serviço encerra a compra sem ele', () => {
    const cards = allCards(boardNamed('Compras').lanes);
    const notebook = cards.find((card) => card.id === 'card-11');
    const terms = cards.find((card) => card.id === 'card-12');

    expect(notebook?.process?.data?.asset?.exit).toBe('Sim');
    expect(notebook?.process?.data?.['register-asset']?.values).toEqual({
      numeros: 'PAT-2026-0517',
      local: 'Escritório, Financeiro',
    });
    expect(terms?.process?.data?.asset?.exit).toBe('Não');
    expect(terms?.process?.data?.['register-asset']).toBeUndefined();
  });

  it('o patrimônio que a compra registra é o do termo da admissão, e o desligamento devolve pelo número', () => {
    const purchases = allCards(boardNamed('Compras').lanes);
    const people = allCards(boardNamed('Pessoas').lanes);
    const notebook = purchases.find((card) => card.id === 'card-11');
    const analyst = people.find((card) => card.id === 'card-2');
    const leaver = people.find((card) => card.id === 'card-6');

    const registered = notebook?.process?.data?.['register-asset']?.values;
    const handedOver = analyst?.process?.data?.['first-day']?.values;
    const announced = leaver?.process?.data?.register?.values;
    const returned = leaver?.process?.data?.collect?.values;

    expect(handedOver?.patrimonio_entregue).toBe(registered?.numeros);
    expect(returned?.patrimonio_devolvido).toBe('PAT-2025-0311');
    expect(returned?.patrimonio_devolvido).toBe(announced?.patrimonio);
  });

  it('todo caminho de toda versão publicada tem um card que passou por ele ou está parado nele', () => {
    expect(waysWithoutCard()).toEqual([]);
  });

  it('recusa a relação que aponta um quadro ou um card que não existe', () => {
    expect(() => withDemoLinks([])).toThrow('que não existe');
  });

  it('todo card se relaciona com algum card de outro quadro', () => {
    const lonely: string[] = [];
    for (const { name, board } of demoBoards()) {
      for (const card of allCards(board.lanes)) {
        if ((card.relations ?? []).length === 0) {
          lonely.push(`${name}: ${card.title}`);
        }
      }
    }

    expect(lonely).toEqual([]);
  });

  it('toda relação está gravada nos dois cards, com o código e o título atuais', () => {
    const boards = demoBoards();
    const problems: string[] = [];
    for (const owner of boards) {
      for (const card of allCards(owner.board.lanes)) {
        for (const relation of card.relations ?? []) {
          const other = boards.find((item) => item.id === relation.boardId);
          const target = other
            ? allCards(other.board.lanes).find(
                (item) => item.id === relation.cardId,
              )
            : undefined;
          const back = target?.relations?.some(
            (item) => item.boardId === owner.id && item.cardId === card.id,
          );
          if (
            target === undefined ||
            !back ||
            target.title !== relation.title
          ) {
            problems.push(`${owner.name}: ${card.title} -> ${relation.key}`);
          }
        }
      }
    }

    expect(problems).toEqual([]);
  });

  it('todo card com etapa entregue tem o card filho ligado a ela', () => {
    for (const { board } of demoBoards()) {
      const cards = allCards(board.lanes);
      for (const card of cards) {
        for (const token of card.process?.tokens ?? []) {
          if (token.delegateId === undefined) {
            continue;
          }
          const child = cards.find((item) => item.id === token.delegateId);
          expect(child?.stepOf).toEqual({ cardId: card.id, tokenId: token.id });
        }
      }
    }
  });

  it('são os dados iniciais gravados no projeto do contrato', () => {
    const documents = JSON.parse(JSON.stringify(demoBoardDocuments()));
    if (process.env.UPDATE_SAMPLES === '1') {
      writeFileSync(SEED_FILE, `${JSON.stringify(documents, null, 2)}\n`);
    }

    expect(readSeed(), HOW_TO_UPDATE).toEqual(documents);
  });
});
