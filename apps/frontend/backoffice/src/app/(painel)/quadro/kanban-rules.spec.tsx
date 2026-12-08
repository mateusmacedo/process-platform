import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import type { BoardRuleName } from '@/shared/api/board-contract';

import {
  announcement,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import {
  boardProcess,
  type ProcessBoardParams,
  processBoard,
  runningCard,
} from './model/process-test-data';
import { readingsDone, WORKSPACE_ID } from './service-screen-test-kit';
import { SCREEN_BOARD_ID } from './store/board-seed-test-data';
import type { FakeBoardService } from './store/board-service-test-kit';

/** As regras, na ordem em que a janela as mostra; só a última não depende da coluna de conclusão. */
const RULE_LABELS = [
  'Card pai espera os filhos',
  'Card pai acompanha os filhos',
  'Conclusão espera o processo',
  'Processo concluído conclui o card',
  'Conclusão espera as dependências',
  'Card filho herda do pai',
];

const NEEDS_DONE_LANE =
  'Depende da coluna de conclusão: escolha uma acima para usar esta regra.';

/** Quadro com o card "Tarefa" na coluna A fazer. */
function plainBoard(params: ProcessBoardParams = {}): Board {
  return processBoard({
    todo: [{ id: 't1', title: 'Tarefa', number: 1 }],
    ...params,
  });
}

async function openSettings(): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', { name: 'Configurar quadro' }));
  return screen.findByRole('dialog', { name: 'Configurar quadro' });
}

function rulesGroup(dialog: HTMLElement): HTMLElement {
  return within(dialog).getByRole('group', { name: 'Regras do quadro' });
}

function rule(dialog: HTMLElement, name: string): HTMLInputElement {
  return within(rulesGroup(dialog)).getByRole<HTMLInputElement>('checkbox', {
    name,
  });
}

/** O texto que explica a regra, ligado à caixa dela. */
function ruleHelp(box: HTMLElement): string {
  const helpId = box.getAttribute('aria-describedby') ?? '';
  return document.getElementById(helpId)?.textContent ?? '';
}

function chooseDoneLane(dialog: HTMLElement, laneId: string): void {
  fireEvent.change(within(dialog).getByLabelText('Coluna de conclusão'), {
    target: { value: laneId },
  });
}

/** Salva a janela e espera ela sair da tela e o quadro anunciar que gravou. */
async function save(dialog: HTMLElement): Promise<void> {
  fireEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
  await waitFor(() =>
    expect(
      screen.queryByRole('dialog', { name: 'Configurar quadro' }),
    ).toBeNull(),
  );
  await waitFor(() =>
    expect(announcement()).toBe('Configuração do quadro salva.'),
  );
}

/** As regras que o serviço guardou para o quadro, em ordem alfabética. */
async function savedRules(
  service: FakeBoardService,
): Promise<readonly BoardRuleName[]> {
  const details = await service.board.viewBoard({
    workspaceId: WORKSPACE_ID,
    boardId: SCREEN_BOARD_ID,
  });
  return details.ok ? [...details.value.rules].sort() : [];
}

describe('ServiceKanbanBoard: regras do quadro', () => {
  afterEach(() => {
    localStorage.clear();
  });

  it('mostra as seis regras desligadas, cada uma com a explicação dela', async () => {
    await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();

    const boxes = within(rulesGroup(dialog)).getAllByRole<HTMLInputElement>(
      'checkbox',
    );

    expect(boxes.map((box) => box.labels?.[0]?.textContent)).toEqual(
      RULE_LABELS,
    );
    expect(boxes.every((box) => !box.checked && !box.disabled)).toBe(true);
    expect(ruleHelp(rule(dialog, 'Card pai espera os filhos'))).toBe(
      'O card pai só entra na coluna de conclusão depois de todos os filhos.',
    );
    expect(ruleHelp(rule(dialog, 'Card pai acompanha os filhos'))).toBe(
      'Quando o último filho chega à coluna de conclusão, o card pai vai junto.',
    );
    expect(ruleHelp(rule(dialog, 'Conclusão espera o processo'))).toBe(
      'O card com processo em andamento não entra na coluna de conclusão.',
    );
    expect(ruleHelp(rule(dialog, 'Processo concluído conclui o card'))).toBe(
      'Quando o processo termina, o card vai para a coluna de conclusão.',
    );
    expect(ruleHelp(rule(dialog, 'Conclusão espera as dependências'))).toBe(
      'O card bloqueado por outro ainda não concluído não entra na coluna de conclusão.',
    );
    expect(ruleHelp(rule(dialog, 'Card filho herda do pai'))).toBe(
      'O card filho novo recebe o responsável e as etiquetas do card pai.',
    );
  });

  it('sem coluna de conclusão, trava as regras que dependem dela e diz o motivo', async () => {
    await renderBoard({ board: plainBoard({ withoutDoneLane: true }) });
    const dialog = await openSettings();

    for (const label of RULE_LABELS.slice(0, 5)) {
      expect(rule(dialog, label).disabled).toBe(true);
      expect(ruleHelp(rule(dialog, label))).toContain(NEEDS_DONE_LANE);
    }
    const inherits = rule(dialog, 'Card filho herda do pai');
    expect(inherits.disabled).toBe(false);
    expect(ruleHelp(inherits)).not.toContain(NEEDS_DONE_LANE);
  });

  it('libera as regras quando a coluna de conclusão é escolhida na janela', async () => {
    await renderBoard({ board: plainBoard({ withoutDoneLane: true }) });
    const dialog = await openSettings();

    chooseDoneLane(dialog, 'done');

    for (const label of RULE_LABELS) {
      expect(rule(dialog, label).disabled).toBe(false);
      expect(ruleHelp(rule(dialog, label))).not.toContain(NEEDS_DONE_LANE);
    }
  });

  it('grava as regras marcadas, anuncia e as mostra marcadas ao reabrir a janela', async () => {
    const service = await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();
    fireEvent.click(rule(dialog, 'Conclusão espera o processo'));
    fireEvent.click(rule(dialog, 'Card filho herda do pai'));

    await save(dialog);

    expect(announcement()).toBe('Configuração do quadro salva.');
    expect(await savedRules(service)).toEqual([
      'childInherits',
      'doneWaitsProcess',
    ]);
    const reopened = await openSettings();
    expect(rule(reopened, 'Conclusão espera o processo').checked).toBe(true);
    expect(rule(reopened, 'Card filho herda do pai').checked).toBe(true);
    expect(rule(reopened, 'Card pai espera os filhos').checked).toBe(false);
  });

  it('desliga a regra que a pessoa desmarca', async () => {
    const service = await renderBoard({
      board: plainBoard({ rules: { childInherits: true } }),
    });
    const dialog = await openSettings();

    fireEvent.click(rule(dialog, 'Card filho herda do pai'));
    await save(dialog);

    expect(await savedRules(service)).toEqual([]);
  });

  it('não grava as regras marcadas quando a pessoa cancela a janela', async () => {
    const service = await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();
    fireEvent.click(rule(dialog, 'Card filho herda do pai'));

    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() =>
      expect(
        screen.queryByRole('dialog', { name: 'Configurar quadro' }),
      ).toBeNull(),
    );

    expect(await savedRules(service)).toEqual([]);
    const reopened = await openSettings();
    expect(rule(reopened, 'Card filho herda do pai').checked).toBe(false);
  });

  it('mantém ligada a regra travada quando o quadro fica sem coluna de conclusão', async () => {
    const service = await renderBoard({
      board: plainBoard({ rules: { doneWaitsProcess: true } }),
    });
    const dialog = await openSettings();

    chooseDoneLane(dialog, '');
    const waits = rule(dialog, 'Conclusão espera o processo');
    expect(waits.disabled).toBe(true);
    expect(waits.checked).toBe(true);
    await save(dialog);

    expect(await savedRules(service)).toEqual(['doneWaitsProcess']);
  });

  it('mantém o foco na caixa da regra depois de marcá-la', async () => {
    await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();
    const inherits = rule(dialog, 'Card filho herda do pai');
    inherits.focus();

    fireEvent.click(inherits);

    expect(inherits.checked).toBe(true);
    expect(document.activeElement).toBe(inherits);
  });

  it('a regra gravada passa a valer: o card com processo em andamento não entra na coluna de conclusão', async () => {
    await renderBoard({
      board: processBoard({
        todo: [runningCard({ id: 'c1' })],
        processes: [boardProcess()],
      }),
    });
    const dialog = await openSettings();
    fireEvent.click(rule(dialog, 'Conclusão espera o processo'));
    await save(dialog);
    openCard('Card c1');
    await readingsDone();

    fireEvent.change(within(detailsPanel()).getByLabelText('Coluna'), {
      target: { value: 'done' },
    });

    expect(
      await screen.findByText(
        'O card Card c1 tem o processo Processo em andamento: conclua ou cancele o processo antes de levar o card para Concluído.',
      ),
    ).toBeTruthy();
    const lane = within(detailsPanel()).getByLabelText<HTMLSelectElement>(
      'Coluna',
    );
    expect(lane.value).toBe('todo');
  });
});
