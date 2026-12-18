import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import type { BoardRuleName } from '@/shared/api/board-contract';

import { announcement, renderBoard } from './board-screen-test-kit';
import type { Board } from './model/board';
import { type TestBoardParams, testBoard } from './model/board-test-data';
import { WORKSPACE_ID } from './service-screen-test-kit';
import { SCREEN_BOARD_ID } from './store/board-seed-test-data';
import type { FakeBoardService } from './store/board-service-test-kit';

/** As barreiras da política do movimento, na ordem em que a janela as mostra; todas dependem da coluna de conclusão. */
const RULE_LABELS = [
  'Card pai espera os filhos',
  'Conclusão espera o processo',
  'Conclusão espera as dependências',
];

const NEEDS_DONE_LANE =
  'Depende da coluna de conclusão: escolha uma acima para usar esta regra.';

/** Quadro com o card "Tarefa" na coluna A fazer. */
function plainBoard(params: TestBoardParams = {}): Board {
  return testBoard({
    todo: [{ id: 't1', title: 'Tarefa', number: 1 }],
    ...params,
  });
}

async function openSettings(): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', { name: 'Configurar quadro' }));
  return screen.findByRole('dialog', { name: 'Configurar quadro' });
}

function rulesGroup(dialog: HTMLElement): HTMLElement {
  return within(dialog).getByRole('group', { name: 'Política do movimento' });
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

  it('mostra as três barreiras desligadas, cada uma com a explicação dela e o aviso das automações', async () => {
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
    expect(ruleHelp(rule(dialog, 'Conclusão espera o processo'))).toBe(
      'O card com processo em andamento não entra na coluna de conclusão.',
    );
    expect(ruleHelp(rule(dialog, 'Conclusão espera as dependências'))).toBe(
      'O card bloqueado por outro ainda não concluído não entra na coluna de conclusão.',
    );
    expect(
      within(dialog).getByText(/configure-as na tela Automações/),
    ).toBeTruthy();
  });

  it('sem coluna de conclusão, trava as três barreiras e diz o motivo', async () => {
    await renderBoard({ board: plainBoard({ withoutDoneLane: true }) });
    const dialog = await openSettings();

    for (const label of RULE_LABELS) {
      expect(rule(dialog, label).disabled).toBe(true);
      expect(ruleHelp(rule(dialog, label))).toContain(NEEDS_DONE_LANE);
    }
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

  it('grava as barreiras marcadas, anuncia e as mostra marcadas ao reabrir a janela', async () => {
    const service = await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();
    fireEvent.click(rule(dialog, 'Conclusão espera o processo'));
    fireEvent.click(rule(dialog, 'Card pai espera os filhos'));

    await save(dialog);

    expect(announcement()).toBe('Configuração do quadro salva.');
    expect(await savedRules(service)).toEqual([
      'doneWaitsProcess',
      'parentWaitsChildren',
    ]);
    const reopened = await openSettings();
    expect(rule(reopened, 'Conclusão espera o processo').checked).toBe(true);
    expect(rule(reopened, 'Card pai espera os filhos').checked).toBe(true);
    expect(rule(reopened, 'Conclusão espera as dependências').checked).toBe(
      false,
    );
  });

  it('desliga a barreira que a pessoa desmarca', async () => {
    const service = await renderBoard({
      board: plainBoard({ rules: { doneWaitsProcess: true } }),
    });
    const dialog = await openSettings();

    fireEvent.click(rule(dialog, 'Conclusão espera o processo'));
    await save(dialog);

    expect(await savedRules(service)).toEqual([]);
  });

  it('não grava as barreiras marcadas quando a pessoa cancela a janela', async () => {
    const service = await renderBoard({ board: plainBoard() });
    const dialog = await openSettings();
    fireEvent.click(rule(dialog, 'Card pai espera os filhos'));

    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() =>
      expect(
        screen.queryByRole('dialog', { name: 'Configurar quadro' }),
      ).toBeNull(),
    );

    expect(await savedRules(service)).toEqual([]);
    const reopened = await openSettings();
    expect(rule(reopened, 'Card pai espera os filhos').checked).toBe(false);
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
    const parentWaits = rule(dialog, 'Card pai espera os filhos');
    parentWaits.focus();

    fireEvent.click(parentWaits);

    expect(parentWaits.checked).toBe(true);
    expect(document.activeElement).toBe(parentWaits);
  });
});
