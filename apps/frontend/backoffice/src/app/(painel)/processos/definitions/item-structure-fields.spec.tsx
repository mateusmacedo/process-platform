import { fireEvent, screen, within } from '@testing-library/react';

import type { ItemStructure, SchemaProperty } from '../model/declarations';
import { PURCHASE_ITEM } from '../model/item-structure-test-kit';
import {
  commit,
  controlOf,
  fieldAt,
  openItems,
  pick,
  press,
  propertiesSeen,
} from './items-tab-test-kit';

const TEXT: SchemaProperty = { type: 'string' };

function simpleFields(count: number): Record<string, SchemaProperty> {
  const properties: Record<string, SchemaProperty> = {};
  for (let index = 1; index <= count; index += 1) {
    properties[`c${index}`] = TEXT;
  }
  return properties;
}

function optionTexts(control: HTMLElement): (string | null)[] {
  return within(control)
    .getAllByRole('option')
    .map((option) => option.textContent);
}

describe('ItemStructureFields: grupos e listas', () => {
  it('monta um grupo e uma lista de grupos sem escrever JSON', () => {
    const seen = openItems({ items: [{ id: 'pedido' }] });

    press('Adicionar campo');
    commit(controlOf('campo_1', 'Nome do campo'), 'endereco');
    pick(controlOf('endereco', 'Tipo'), 'group');
    expect(screen.getByText('Nenhum campo neste grupo.')).toBeDefined();
    press('Adicionar campo em endereco');
    commit(controlOf('endereco.campo_1', 'Nome do campo'), 'rua');
    press('Adicionar campo');
    commit(controlOf('campo_1', 'Nome do campo'), 'itens');
    pick(controlOf('itens', 'Tipo'), 'list');
    pick(controlOf('itens', 'Cada item da lista'), 'group');
    press('Adicionar campo em itens');
    pick(controlOf('itens[].campo_1', 'Tipo'), 'number');

    expect(propertiesSeen(seen)).toEqual({
      endereco: { type: 'object', properties: { rua: { type: 'string' } } },
      itens: {
        type: 'array',
        items: { type: 'object', properties: { campo_1: { type: 'number' } } },
      },
    });
    expect(
      screen.getByRole('group', { name: 'Campos de endereco' }),
    ).toBeDefined();
    expect(
      screen.getByRole('group', { name: 'Campos de cada item de itens' }),
    ).toBeDefined();
  });

  it('muda um campo de dentro e deixa o resto do documento como estava', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('itens[].imposto.aliquota', 'Título'), 'Alíquota');

    const before = PURCHASE_ITEM.structure?.properties;
    expect(propertiesSeen(seen)).toEqual({
      ...before,
      itens: {
        type: 'array',
        items: {
          type: 'object',
          properties: {
            preco: { type: 'number' },
            imposto: {
              type: 'object',
              properties: { aliquota: { type: 'number', title: 'Alíquota' } },
            },
          },
          required: ['preco'],
          additionalProperties: false,
        },
      },
    });
  });

  it('junta no desfazer a digitação do mesmo campo de dentro, pela posição dele', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('endereco.rua', 'Título'), 'R');
    fireEvent.click(controlOf('endereco.uf', 'Obrigatório'));
    pick(controlOf('numero', 'Título'), 'N');

    expect(seen.keys).toEqual([
      'item:pedido:1:0:title',
      undefined,
      'item:pedido:0:title',
    ]);
  });

  it('mantém o mesmo campo na tela ao renomear, para o foco não se perder', () => {
    openItems({ items: [PURCHASE_ITEM] });
    const name = controlOf('endereco.rua', 'Nome do campo');

    commit(name, 'logradouro');

    expect(controlOf('endereco.logradouro', 'Nome do campo')).toBe(name);
  });

  it('recusa o nome repetido só dentro do mesmo grupo', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    commit(controlOf('endereco.rua', 'Nome do campo'), 'uf');
    expect(screen.getByText('Outro campo já tem esse nome.')).toBeDefined();
    commit(controlOf('endereco.rua', 'Nome do campo'), 'numero');

    expect(propertiesSeen(seen)?.endereco).toMatchObject({
      properties: { numero: { type: 'string' } },
      required: ['numero'],
    });
  });

  it('remove um campo de dentro sem tocar nos outros', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    press('Remover o campo endereco.uf');

    expect(propertiesSeen(seen)?.endereco).toEqual({
      type: 'object',
      title: 'Endereço',
      additionalProperties: false,
      properties: { rua: { type: 'string' } },
      required: ['rua'],
    });
  });
});

describe('ItemStructureFields: troca de tipo', () => {
  it('pergunta antes de apagar os campos de dentro e mantém tudo ao desistir', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('endereco', 'Tipo'), 'text');

    expect(
      screen.getByRole('region', {
        name: 'Trocar o tipo de "endereco" apaga os 2 campos de dentro.',
      }),
    ).toBeDefined();
    expect(document.activeElement?.textContent).toBe('Manter como está');
    press('Manter como está');

    expect(seen.keys).toEqual([]);
    expect(screen.queryByText(/apaga os 2 campos/)).toBeNull();
    expect(document.activeElement).toBe(controlOf('endereco', 'Tipo'));
    expect(controlOf('endereco', 'Tipo')).toHaveProperty('value', 'group');
  });

  it('apaga os campos de dentro só depois da confirmação', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('endereco', 'Tipo'), 'text');
    press('Trocar e apagar');

    expect(propertiesSeen(seen)?.endereco).toEqual({
      type: 'string',
      title: 'Endereço',
    });
    expect(
      screen.queryByRole('button', { name: 'Trocar e apagar' }),
    ).toBeNull();
  });

  it('pergunta também ao trocar o que cada item da lista guarda', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('itens', 'Cada item da lista'), 'text');
    expect(
      screen.getByText('Trocar o tipo de "itens" apaga os 3 campos de dentro.'),
    ).toBeDefined();
    press('Trocar e apagar');

    expect(propertiesSeen(seen)?.itens).toEqual({
      type: 'array',
      items: { type: 'string' },
    });
  });

  it('esquece a pergunta quando os campos de dentro já saíram', () => {
    openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('itens[].imposto', 'Tipo'), 'text');
    expect(screen.getByText(/apaga o campo de dentro/)).toBeDefined();
    press('Remover o campo itens[].imposto.aliquota');

    expect(screen.queryByText(/apaga o campo de dentro/)).toBeNull();
  });

  it('troca sem perguntar quando não há campo de dentro', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });

    pick(controlOf('datas', 'Cada item da lista'), 'number');
    pick(controlOf('canais', 'Tipo'), 'boolean');

    expect(propertiesSeen(seen)).toMatchObject({
      datas: { type: 'array', items: { type: 'number' } },
      canais: { type: 'boolean', title: 'Canais' },
    });
  });
});

describe('ItemStructureFields: limites', () => {
  it('muda as opções de cada item da lista e recusa as que não servem', () => {
    const seen = openItems({ items: [PURCHASE_ITEM] });
    const options = () => controlOf('canais', 'Opções (uma por linha)');

    commit(options(), 'site\n\n loja \nsite\napp');
    expect(propertiesSeen(seen)?.canais).toMatchObject({
      items: { type: 'string', enum: ['site', 'loja', 'app'] },
    });
    commit(options(), ' ');
    expect(screen.getByText('Informe ao menos uma opção.')).toBeDefined();
    commit(options(), 'x'.repeat(81));
    expect(screen.getByText('Cada opção tem até 80 caracteres.')).toBeDefined();
    commit(
      options(),
      Array.from({ length: 51 }, (_, index) => `op ${index}`).join('\n'),
    );
    expect(screen.getByText('Use até 50 opções.')).toBeDefined();

    expect(seen.keys).toHaveLength(1);
  });

  it('não deixa passar de 30 campos no mesmo grupo e diz por quê', () => {
    openItems({
      items: [
        {
          id: 'cheio',
          structure: { type: 'object', properties: simpleFields(30) },
        },
      ],
    });
    const add = screen.getByRole('button', {
      name: 'Adicionar campo',
      description: 'Aqui cabem até 30 campos.',
    });

    expect(add.hasAttribute('disabled')).toBe(true);
  });

  it('não oferece grupo no quinto nível e explica', () => {
    openItems({
      items: [
        {
          id: 'fundo',
          structure: {
            type: 'object',
            properties: {
              a: {
                type: 'object',
                properties: {
                  b: {
                    type: 'object',
                    properties: {
                      c: {
                        type: 'object',
                        properties: {
                          d: { type: 'object', properties: { e: TEXT } },
                        },
                      },
                    },
                  },
                },
              },
            },
          },
        },
      ],
    });

    const last = controlOf('a.b.c.d.e', 'Tipo');
    expect(optionTexts(last)).not.toContain('Grupo de campos');
    expect(optionTexts(last)).toContain('Lista');
    expect(
      within(fieldAt('a.b.c.d.e')).getByText(/a estrutura vai até 5 níveis/),
    ).toBeDefined();
    expect(optionTexts(controlOf('a.b.c.d', 'Tipo'))).toContain(
      'Grupo de campos',
    );
  });

  it('mostra o grupo que já veio fundo demais, sem deixar acrescentar campo nele', () => {
    let deepest: object = { type: 'object', properties: { f: TEXT } };
    for (const name of ['e', 'd', 'c', 'b', 'a']) {
      deepest = { type: 'object', properties: { [name]: deepest } };
    }
    openItems({
      items: [{ id: 'fundo', structure: deepest as ItemStructure }],
    });

    expect(fieldAt('a.b.c.d.e.f')).toBeDefined();
    expect(
      screen
        .getByRole('button', {
          name: 'Adicionar campo em a.b.c.d.e',
          description: 'A estrutura vai até 5 níveis.',
        })
        .hasAttribute('disabled'),
    ).toBe(true);
  });
});

describe('ItemStructureFields: problemas e leitura', () => {
  it('mostra cada problema no campo do caminho, e no item o que não é de um campo', () => {
    const issue = (itemId: string, message: string) =>
      ({ key: itemId, itemId, message, severity: 'error' }) as const;
    openItems({
      items: [PURCHASE_ITEM],
      issues: [
        issue('pedido.itens[].preco', 'Preço com problema.'),
        issue('pedido.canais[]', 'Opções com problema.'),
        issue('pedido', 'Campos demais.'),
      ],
    });

    expect(
      within(fieldAt('itens[].preco')).getByText('Preço com problema.'),
    ).toBeDefined();
    expect(
      within(fieldAt('canais')).getByText('Opções com problema.'),
    ).toBeDefined();
    const structure = screen.getByRole('group', {
      name: 'Campos da estrutura',
    });
    expect(within(structure).queryByText('Campos demais.')).toBeNull();
    expect(screen.getAllByText('Campos demais.')).toHaveLength(1);
  });

  it('mostra a estrutura inteira a quem só lê, sem nenhum botão', () => {
    openItems({ items: [PURCHASE_ITEM], readOnly: true });

    expect(fieldAt('endereco.uf')).toBeDefined();
    expect(fieldAt('itens[].imposto.aliquota')).toBeDefined();
    expect(screen.queryAllByRole('button')).toEqual([]);
    expect(controlOf('itens', 'Cada item da lista')).toHaveProperty(
      'disabled',
      true,
    );
    expect(controlOf('endereco.rua', 'Nome do campo')).toHaveProperty(
      'disabled',
      true,
    );
  });
});
