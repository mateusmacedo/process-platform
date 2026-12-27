import { screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';
import {
  amount,
  change,
  note,
  origin,
  renderSettings,
} from './form-builder-test-kit';

const SUMMARY = 'Dados de cada item';
const INITIAL = 'Valor inicial do campo Valor aprovado';

const partners: StepField = {
  id: 'partners',
  label: 'Sócios',
  type: 'group',
  required: false,
  fields: [{ id: 'name', label: 'Nome', type: 'text', required: false }],
};

describe('dados da repetição no valor inicial', () => {
  it('oferece, no "para cada", o item, o número dele e as contagens', () => {
    renderSettings({ field: amount, kind: 'for-each' });

    expect(screen.getByText(SUMMARY)).toBeTruthy();
    expect(
      screen.getAllByRole('listitem').map((item) => item.textContent),
    ).toEqual([
      'repeticao.item: o valor do item na lista de origem',
      'repeticao.numero: o número do item, a partir de 1',
      'repeticao.total: quantos itens a lista tem',
      'repeticao.criadas: quantos itens já abriram, até agora',
      'repeticao.ativas: quantos itens estão abertos',
      'repeticao.concluidas: quantos itens já terminaram',
    ]);
  });

  it('grava a expressão que lê a repetição', () => {
    const onChange = renderSettings({ field: amount, kind: 'for-each' });

    change({ name: INITIAL, value: 'repeticao.numero' });

    expect(onChange).toHaveBeenCalledWith({ initial: 'repeticao.numero' });
  });

  it('oferece, na etapa que se repete, os dados da instância, com o item só na origem por lista', () => {
    renderSettings({
      field: amount,
      repetition: { mode: 'parallel', source: { kind: 'count' } },
    });

    expect(screen.getByText('Dados de cada instância')).toBeTruthy();
    expect(screen.getByText('repeticao.numero')).toBeTruthy();
    expect(screen.queryByText('repeticao.item')).toBeNull();
  });

  it.each<{ readonly kind: BlockKind; readonly field: StepField }>([
    { kind: 'human-task', field: amount },
    { kind: 'approval', field: origin },
    { kind: 'decision', field: note },
  ])('não oferece a repetição no bloco $kind, que não repete', (step) => {
    renderSettings(step);

    expect(screen.queryByText(SUMMARY)).toBeNull();
  });

  it('não oferece a repetição no grupo, que não tem valor inicial', () => {
    renderSettings({ field: partners, kind: 'for-each' });

    expect(screen.queryByText(SUMMARY)).toBeNull();
  });
});
