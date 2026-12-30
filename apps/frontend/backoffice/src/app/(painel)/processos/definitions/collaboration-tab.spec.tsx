import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakePartnerApi } from '@/shared/api/partner-api-fake';
import { refusal } from '@/shared/api/process-api-fake';

import type { CallableSource } from '../callable-processes';
import type { Collaboration } from '../model/collaboration';
import { SHOP_COLLABORATION } from '../model/collaboration-test-kit';
import type { ProcessIssue } from '../model/issues';
import {
  COMPANY,
  card,
  renderTab,
  settleReadings,
} from './collaboration-tab-test-kit';

const SUPPLIER = 'Participante: Fornecedor';
const NEW_PARTICIPANT = { name: 'Novo participante' };

const SELLING: CallableSource = {
  processes: [{ definitionId: 'process-7', name: 'Vender', versions: [1, 2] }],
  readVersion: async () => ({ kind: 'failed', message: 'Fora do ar.' }),
};

function choose(field: HTMLElement, value: string) {
  fireEvent.change(field, { target: { value } });
}

const optionsOf = (select: HTMLElement) =>
  within(select)
    .getAllByRole('option')
    .map((option) => option.textContent);

describe('CollaborationTab: participantes', () => {
  it('começa vazia e cria o primeiro participante junto do próprio processo', async () => {
    const { collaboration } = renderTab({ processName: 'Comprar' });

    expect(
      screen.getByText(/Este processo não conversa com ninguém/),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', NEW_PARTICIPANT));
    await settleReadings();

    expect(card('Participante: Comprar')).toBeTruthy();
    expect(card('Participante: Participante 1')).toBeTruthy();
    expect(collaboration()?.participants).toEqual([
      { id: 'novo-2', name: 'Comprar', processRef: { self: true } },
      { id: 'novo-3', name: 'Participante 1' },
    ]);
  });

  it('chama de "Este processo" o participante do processo cujo nome não chegou', async () => {
    renderTab();

    fireEvent.click(screen.getByRole('button', NEW_PARTICIPANT));
    await settleReadings();

    expect(card('Participante: Este processo')).toBeTruthy();
  });

  it('diz que o desenho no canvas vem depois', async () => {
    renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    expect(screen.getByText(/no canvas vem numa próxima etapa/)).toBeTruthy();
  });

  it('muda o nome e a documentação, e o nome apagado sai do rascunho', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();
    const supplier = card(SUPPLIER);

    choose(within(supplier).getByLabelText('Documentação'), 'Quem vende');
    choose(within(supplier).getByLabelText('Nome'), '');

    expect(card('Participante: sem nome')).toBe(supplier);
    expect(collaboration()?.participants[1]).toMatchObject({
      name: undefined,
      documentation: [{ text: 'Quem vende' }],
    });
  });

  it('muda o nome e a documentação da colaboração', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    choose(screen.getByLabelText('Nome da colaboração'), 'Compras');
    choose(screen.getAllByLabelText('Documentação')[0], 'Com quem compramos');

    expect(collaboration()).toMatchObject({
      name: 'Compras',
      documentation: [{ text: 'Com quem compramos' }],
    });
  });

  it('remove o participante com os fluxos dele e diz quantos saíram', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover o participante Fornecedor',
      }),
    );

    expect(
      screen.getByText(
        'Fornecedor saiu da colaboração, com 1 fluxo de mensagem. Use Desfazer para voltar.',
      ),
    ).toBeTruthy();
    expect(collaboration()?.participants).toHaveLength(1);
    expect(collaboration()?.messageFlows).toEqual([]);
  });

  it('remover um participante sem fluxo não fala de fluxos, e o aviso some na mudança seguinte', async () => {
    renderTab({ initial: { ...SHOP_COLLABORATION, messageFlows: [] } });
    await settleReadings();

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover o participante Fornecedor',
      }),
    );
    const notice = 'Fornecedor saiu da colaboração. Use Desfazer para voltar.';
    expect(screen.getByText(notice)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', NEW_PARTICIPANT));

    expect(screen.queryByText(notice)).toBeNull();
  });
});

describe('CollaborationTab: processo do participante', () => {
  const processOf = (name: string) =>
    within(card(name)).getByLabelText('Processo');

  it('só oferece "Este processo" enquanto nenhum outro participante o é, e diz por quê', async () => {
    renderTab({ initial: SHOP_COLLABORATION, callable: SELLING });
    await settleReadings();

    expect(optionsOf(processOf(SUPPLIER))).toEqual([
      'Sem processo (caixa-preta)',
      'Vender, versão 2',
      'Vender, versão 1',
    ]);
    expect(
      within(card(SUPPLIER)).getByText(
        /Loja já é este processo, e só um participante pode ser/,
      ),
    ).toBeTruthy();
    expect(optionsOf(processOf('Participante: Loja'))).toContain(
      'Este processo',
    );
  });

  it('escolhe a versão publicada de outro processo e volta a este', async () => {
    const { collaboration } = renderTab({
      initial: { ...SHOP_COLLABORATION, messageFlows: [] },
      callable: SELLING,
    });
    await settleReadings();
    const shop = 'Participante: Loja';

    choose(processOf(shop), 'process-7:2');
    expect(collaboration()?.participants[0].processRef).toEqual({
      definitionId: 'process-7',
      name: 'Vender',
      version: 2,
    });
    expect(
      within(card(shop)).getByText('Usa a versão 2 de Vender.'),
    ).toBeTruthy();

    choose(processOf(shop), 'self');
    expect(collaboration()?.participants[0].processRef).toEqual({ self: true });
  });

  it('mantém à vista a versão gravada que saiu da lista', async () => {
    const participants = [
      {
        id: 'p-antigo',
        name: 'Antigo',
        processRef: { definitionId: 'process-1', name: 'Fechado', version: 4 },
      },
    ];
    renderTab({ initial: { ...SHOP_COLLABORATION, participants } });
    await settleReadings();

    expect(optionsOf(processOf('Participante: Antigo'))).toContain(
      'Fechado, versão 4',
    );
  });

  it('avisa quando a ponta de um fluxo volta para a borda com a troca do processo', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    choose(processOf('Participante: Loja'), '');

    expect(
      screen.getByText(
        /A ponta de 1 fluxo de mensagem voltou para a borda de Loja/,
      ),
    ).toBeTruthy();
    expect(collaboration()?.messageFlows[0].sourceRef).toEqual({
      participantRef: 'p-loja',
    });
  });
});

describe('CollaborationTab: contorno do Pool', () => {
  const outlineOf = (name: string) =>
    within(card(name)).getByRole<HTMLInputElement>('checkbox', {
      name: 'Pool com contorno',
    });

  it('recusa o segundo Pool sem contorno e diz de quem é o primeiro', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    fireEvent.click(outlineOf(SUPPLIER));

    expect(within(card(SUPPLIER)).getByRole('alert').textContent).toBe(
      'Só um Pool pode ficar sem contorno, e o de Loja já está assim.',
    );
    expect(outlineOf(SUPPLIER).checked).toBe(true);
    expect(collaboration()).toEqual(SHOP_COLLABORATION);
  });

  it('com o próprio processo contornado, o outro pode ficar sem', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    fireEvent.click(outlineOf('Participante: Loja'));
    fireEvent.click(outlineOf(SUPPLIER));

    expect(
      collaboration()?.participants.map(({ outlined }) => outlined),
    ).toEqual([true, false]);
  });
});

describe('CollaborationTab: parceiros', () => {
  it('marca e desmarca a empresa e o papel do participante', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();
    const shop = within(card('Participante: Loja'));

    fireEvent.click(shop.getByRole('checkbox', { name: 'Papelaria Aurora' }));
    fireEvent.click(shop.getByRole('checkbox', { name: 'Banco' }));
    expect(collaboration()?.participants[0]).toMatchObject({
      partnerEntityRefs: ['pe-aurora'],
      partnerRoleRefs: ['pr-banco'],
    });
    fireEvent.click(shop.getByRole('checkbox', { name: 'Banco' }));

    expect(collaboration()?.participants[0].partnerRoleRefs).toBeUndefined();
  });

  it('mostra o parceiro escolhido que saiu do cadastro, para a pessoa o tirar', async () => {
    const { collaboration } = renderTab({
      initial: SHOP_COLLABORATION,
      partners: fakePartnerApi([COMPANY]),
    });
    await settleReadings();

    fireEvent.click(
      within(card(SUPPLIER)).getByRole('checkbox', {
        name: 'Papel que não está nos parceiros (pr-banco)',
      }),
    );

    expect(collaboration()?.participants[1].partnerRoleRefs).toBeUndefined();
    expect(
      within(card(SUPPLIER)).getByText('Nenhum papel nos parceiros do espaço.'),
    ).toBeTruthy();
  });

  it('enquanto os parceiros não chegam, diz quantos estão escolhidos', () => {
    const partners = fakePartnerApi();
    vi.spyOn(partners, 'listPartners').mockReturnValue(
      new Promise(() => undefined),
    );
    renderTab({ initial: SHOP_COLLABORATION, partners });

    expect(screen.getByText('Lendo os parceiros do espaço…')).toBeTruthy();
    const supplier = within(card(SUPPLIER));
    expect(supplier.getByText('1 empresa escolhida.')).toBeTruthy();
    expect(supplier.getByText('1 papel escolhido.')).toBeTruthy();
    expect(
      within(card('Participante: Loja')).getByText('0 empresas escolhidas.'),
    ).toBeTruthy();
  });

  it('mostra a falha da leitura e lê de novo a pedido', async () => {
    const partners = fakePartnerApi([COMPANY]);
    partners.failNext('listPartners', failed({ kind: 'server', status: 500 }));
    renderTab({ initial: SHOP_COLLABORATION, partners });

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Não foi possível ler os parceiros.');
    fireEvent.click(
      within(alert).getByRole('button', { name: 'Tentar de novo' }),
    );

    await settleReadings();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('sem permissão de ler parceiros, diz isso e mantém os escolhidos', async () => {
    const partners = fakePartnerApi([COMPANY]);
    partners.failNext('listPartners', refusal(403, 'forbidden'));
    const { collaboration } = renderTab({
      initial: SHOP_COLLABORATION,
      partners,
    });

    const alert = await screen.findByRole('alert');

    expect(alert.textContent).toContain(
      'Você não tem permissão para ver os parceiros deste espaço. Os que já estão escolhidos continuam no processo.',
    );
    expect(collaboration()).toEqual(SHOP_COLLABORATION);
  });

  it('sem parceiros, leva quem administra o espaço ao cadastro', async () => {
    renderTab({
      initial: SHOP_COLLABORATION,
      partners: fakePartnerApi(),
      permissions: ['processes:read', 'workspace:manage'],
    });

    const link = await screen.findByRole('link', { name: 'Parceiros' });

    expect(link.getAttribute('href')).toBe(
      '/administracao/parceiros?espaco=w-1',
    );
  });

  it('sem parceiros, diz a quem só desenha quem os cadastra', async () => {
    renderTab({ initial: SHOP_COLLABORATION, partners: fakePartnerApi() });

    expect(
      await screen.findByText(/Quem administra o espaço os cadastra/),
    ).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Parceiros' })).toBeNull();
  });

  it('sem espaço ativo, não pede os parceiros', async () => {
    const partners = fakePartnerApi([COMPANY]);
    const list = vi.spyOn(partners, 'listPartners');
    renderTab({ initial: SHOP_COLLABORATION, partners, workspaceId: null });

    await waitFor(() =>
      expect(screen.getAllByRole('alert').length).toBeGreaterThan(0),
    );
    expect(list).not.toHaveBeenCalled();
  });
});

describe('CollaborationTab: problemas e leitura', () => {
  const issues: readonly ProcessIssue[] = [
    {
      key: 'partner-unknown:p-fornecedor:partnerEntityRefs:pe-aurora',
      message: 'Cita uma empresa que não existe.',
      severity: 'error',
      itemId: 'p-fornecedor',
    },
    {
      key: 'participant-self-repeated:p-fornecedor',
      message: 'Repete o próprio processo.',
      severity: 'error',
      itemId: 'p-fornecedor',
    },
    {
      key: 'duplicate-declaration-id:col-compra',
      message: 'O id é usado por mais de uma definição.',
      severity: 'error',
      itemId: 'col-compra',
    },
    {
      key: 'version-uses-limit',
      message: 'O processo usa mais de 48 conexões e parceiros.',
      severity: 'error',
    },
  ];

  it('põe cada problema uma vez, junto do que ele cita', async () => {
    renderTab({ initial: SHOP_COLLABORATION, issues });
    await settleReadings();

    const companies = within(card(SUPPLIER)).getByRole('group', {
      name: 'Empresas',
    });
    expect(
      within(companies).getByText('Cita uma empresa que não existe.'),
    ).toBeTruthy();
    expect(
      within(card(SUPPLIER)).getByText('Repete o próprio processo.'),
    ).toBeTruthy();
    for (const { message } of issues) {
      expect(screen.getAllByText(message)).toHaveLength(1);
    }
  });

  it('quem só lê vê tudo desligado e sem os botões de mudar', async () => {
    renderTab({ initial: SHOP_COLLABORATION, readOnly: true });
    await settleReadings();

    const names = screen.getAllByRole<HTMLInputElement>('textbox');
    expect(names.every((field) => field.disabled)).toBe(true);
    const choices = screen.getAllByRole<HTMLSelectElement>('combobox');
    expect(choices.every((field) => field.disabled)).toBe(true);
    const boxes = screen.getAllByRole<HTMLInputElement>('checkbox');
    expect(boxes.every((field) => field.disabled)).toBe(true);
    expect(screen.queryAllByRole('button')).toEqual([]);
  });

  it('quem só lê o processo sem colaboração não vê o botão de criar', () => {
    renderTab({ readOnly: true });

    expect(
      screen.getByText(/Este processo não conversa com ninguém/),
    ).toBeTruthy();
    expect(screen.queryByRole('button', NEW_PARTICIPANT)).toBeNull();
  });

  it('mostra a colaboração que só tem nome, sem participantes', async () => {
    const named: Collaboration = {
      id: 'c',
      name: 'Compras',
      participants: [],
      messageFlows: [],
    };
    const { collaboration } = renderTab({ initial: named });

    expect(
      screen.getByLabelText<HTMLInputElement>('Nome da colaboração').value,
    ).toBe('Compras');
    fireEvent.click(screen.getByRole('button', NEW_PARTICIPANT));
    await settleReadings();

    expect(collaboration()).toMatchObject({ id: 'c', name: 'Compras' });
    expect(collaboration()?.participants).toHaveLength(2);
  });
});
