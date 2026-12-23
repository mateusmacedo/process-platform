import { fireEvent, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { newStepField } from '../model/step-fields';
import {
  input,
  issueOf,
  openBuilder,
  renderSettings,
  STEP_ID,
} from './form-builder-test-kit';

const contract: StepField = {
  id: 'a1',
  label: 'Contrato',
  type: 'file',
  required: false,
  file: { types: ['pdf'], maxBytes: 102400 },
};

describe('propriedades do campo de arquivo', () => {
  it('nasce com PDF e imagem, 500 KB e sem valor inicial', () => {
    expect(newStepField({ id: 'a1', label: 'Contrato', type: 'file' })).toEqual(
      {
        id: 'a1',
        label: 'Contrato',
        type: 'file',
        required: false,
        file: { types: ['pdf', 'image'], maxBytes: 512000 },
      },
    );
  });

  it('escolhe os tipos e o tamanho em KB, sem valor inicial', () => {
    const onChange = renderSettings({ field: contract });

    fireEvent.click(screen.getByLabelText('Imagem'));
    fireEvent.change(
      screen.getByLabelText('Tamanho máximo em KB do campo Contrato'),
      { target: { value: '200' } },
    );

    expect(onChange).toHaveBeenNthCalledWith(
      1,
      { file: { types: ['pdf', 'image'], maxBytes: 102400 } },
      { discrete: true },
    );
    expect(onChange).toHaveBeenNthCalledWith(
      2,
      { file: { types: ['pdf'], maxBytes: 204800 } },
      { mergeKey: 'a1:file-size' },
    );
    expect(screen.queryByText('Valor inicial')).toBeNull();
  });

  it('aponta a falta de tipo e o tamanho fora do limite', () => {
    renderSettings({
      field: { ...contract, file: { types: [], maxBytes: 0 } },
    });

    expect(
      screen.getByText(
        'O campo de arquivo "Contrato" precisa de ao menos um tipo de arquivo da lista.',
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'O campo de arquivo "Contrato" aceita no máximo 500 KB por arquivo.',
      ),
    ).toBeTruthy();
  });

  it('mostra no controle o que a validação do processo apontou', () => {
    renderSettings({
      field: contract,
      kind: 'automated-task',
      issues: [
        issueOf({
          key: `file-without-person:a1:${STEP_ID}`,
          message: 'Sem pessoa.',
        }),
        issueOf({
          key: `invalid-file-types:a1:${STEP_ID}`,
          message: 'Tipos.',
        }),
        issueOf({
          key: `invalid-file-size:a1:${STEP_ID}`,
          message: 'Tamanho.',
        }),
      ],
    });

    for (const message of ['Sem pessoa.', 'Tipos.', 'Tamanho.']) {
      expect(screen.getByText(message)).toBeTruthy();
    }
  });
});

describe('campo de arquivo no desfazer', () => {
  const size = 'Tamanho máximo em KB do campo Contrato';

  function typeAt(value: string) {
    fireEvent.change(screen.getByLabelText(size), { target: { value } });
  }

  function undo() {
    fireEvent.click(screen.getByRole('button', { name: /Desfazer/ }));
  }

  async function open() {
    await openBuilder({ fields: [contract] });
    fireEvent.click(
      screen.getByRole('button', { name: 'Selecionar o campo Contrato' }),
    );
  }

  it('desfaz cada tipo marcado num passo e a digitação do tamanho em outro', async () => {
    await open();

    fireEvent.click(screen.getByLabelText('Imagem'));
    fireEvent.click(screen.getByLabelText('Texto'));
    typeAt('2');
    typeAt('20');

    undo();
    expect(input(size).value).toBe('100');
    expect(input('Texto').checked).toBe(true);
    undo();
    expect(input('Texto').checked).toBe(false);
    expect(input('Imagem').checked).toBe(true);
  });

  it('aceita só KB inteiro e não muda o que foi digitado', async () => {
    await open();

    typeAt('1.5');

    expect(input(size).value).toBe('100');
    typeAt('');
    expect(input(size).value).toBe('');
  });
});
