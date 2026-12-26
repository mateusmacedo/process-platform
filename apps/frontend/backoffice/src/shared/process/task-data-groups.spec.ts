import { PURCHASE_DATA } from '@/shared/api/task-brief-test-kit';
import type { ProcessDataField } from '@/shared/api/task-process-data-contract';

import { taskDataGroups } from './task-data-groups';

function textOf(field: ProcessDataField): string | undefined {
  const groups = taskDataGroups({
    inputs: [],
    steps: [{ step: 'a', name: 'A', fields: [field] }],
    omittedFields: 0,
  });
  return groups.at(0)?.entries.at(0)?.value;
}

describe('taskDataGroups', () => {
  it('põe a etapa mais recente primeiro', () => {
    const names = taskDataGroups(PURCHASE_DATA).map((group) => group.name);

    expect(names).toEqual(['Cotar preços', 'Registrar pedido']);
  });

  it('mostra cada valor como a pessoa lê, com o rótulo do campo', () => {
    const [recent, first] = taskDataGroups(PURCHASE_DATA);

    expect(recent?.entries).toEqual([
      { id: 'f6', label: 'Cotado em', value: '20/12/2026' },
    ]);
    expect(first?.entries).toEqual([
      { id: 'f1', label: 'Item', value: 'Notebook' },
      { id: 'f2', label: 'Valor', value: '4500' },
      { id: 'f3', label: 'Orçamento', value: 'orcamento.pdf' },
      { id: 'f4', label: 'Centros de custo', value: expect.any(String) },
      { id: 'f5', label: 'Fornecedores', value: 'Alfa, Beta' },
      { id: 'parecer', label: 'Observação', value: 'Urgente' },
    ]);
  });

  it('lê a linha do grupo pelo id do subcampo e a mostra com os rótulos, na ordem do desenho', () => {
    const text = textOf({
      id: 'g',
      label: 'Sócios',
      type: 'group',
      fields: [
        { id: 's-1', label: 'Nome', type: 'text' },
        { id: 's-2', label: 'Desde', type: 'date' },
        { id: 's-3', label: 'Assina', type: 'checkbox' },
      ],
      value: [
        { 's-3': true, 's-2': '2026-01-05', 's-1': 'Ana' },
        { 's-1': 'Beto' },
      ],
    });

    expect(text).toContain('Nome: Ana, Desde: 05/01/2026, Assina: Sim');
    expect(text).toContain('Nome: Beto');
    expect(text).not.toContain('s-1');
  });

  it('mostra a célula de um subcampo que saiu do desenho pelo id dela', () => {
    const text = textOf({
      id: 'g',
      label: 'Sócios',
      type: 'group',
      value: [{ antigo: 'Ana' }],
    });

    expect(text).toContain('antigo: Ana');
  });

  it('mostra um travessão no item do "para cada" que ficou sem valor', () => {
    const files = ['a.pdf', null, 'c.pdf'];
    const checks = [true, null, false];

    expect(textOf({ id: 'f', label: 'F', type: 'file', value: files })).toBe(
      'a.pdf, —, c.pdf',
    );
    expect(
      textOf({ id: 'c', label: 'C', type: 'checkbox', value: checks }),
    ).toBe('Sim, —, Não');
  });

  it('formata as datas de uma lista de datas', () => {
    const text = textOf({
      id: 'd',
      label: 'Datas',
      type: 'list',
      itemType: 'date',
      value: ['2026-12-20', '2026-12-21'],
    });

    expect(text).toBe('20/12/2026, 21/12/2026');
  });

  it('mostra um travessão no valor vazio', () => {
    expect(textOf({ id: 't', label: 'T', type: 'text', value: '' })).toBe('—');
    expect(textOf({ id: 'g', label: 'G', type: 'group', value: [] })).toBe('—');
  });

  it('põe a entrada do subprocesso por último e deixa de fora a etapa sem nenhum campo', () => {
    const groups = taskDataGroups({
      inputs: [{ id: 'p', label: 'Pedido', type: 'text', value: '42' }],
      steps: [
        { step: 'sub/a', name: 'Conferir', fields: [] },
        ...PURCHASE_DATA.steps,
      ],
      omittedFields: 3,
    });

    expect(groups.map((group) => group.name)).toEqual([
      'Cotar preços',
      'Registrar pedido',
      'Entrada do subprocesso',
    ]);
  });
});
