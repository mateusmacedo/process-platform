import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { OpenStep } from '@/shared/api/process-simulation-contract';
import {
  CONDITIONAL_FIELDS,
  rulesLoad,
} from '@/shared/process/form-rule-test-kit';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

vi.mock('@/shared/process/cel-form-rules', async (importOriginal) => {
  const kit = await import('@/shared/process/form-rule-test-kit');
  return kit.stallableCelRules(await importOriginal());
});

function renderStep(open: OpenStep) {
  const onAct = vi.fn();
  render(
    <ul>
      <SimulationStep open={open} busy={false} onAct={onAct} />
    </ul>,
  );
  return onAct;
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

describe('SimulationStep', () => {
  it('preenche os campos de cada tipo e conclui com a observação', () => {
    const onAct = renderStep(
      openStep({
        fields: [
          { id: 'n', label: 'Valor', type: 'number', required: false },
          { id: 'd', label: 'Data', type: 'date', required: false },
          { id: 'l', label: 'Texto longo', type: 'long-text', required: false },
          {
            id: 'c',
            label: 'Lista',
            type: 'choice',
            required: false,
            options: ['A', 'B'],
          },
          { id: 'x', label: 'Marca', type: 'checkbox', required: false },
        ],
      }),
    );

    fireEvent.change(screen.getByLabelText('Valor'), {
      target: { value: '10' },
    });
    fireEvent.change(screen.getByLabelText('Data'), {
      target: { value: '2026-12-01' },
    });
    fireEvent.change(screen.getByLabelText('Texto longo'), {
      target: { value: 'oi' },
    });
    fireEvent.change(screen.getByLabelText('Lista'), {
      target: { value: 'B' },
    });
    fireEvent.click(screen.getByLabelText('Marca'));
    fireEvent.change(screen.getByLabelText('Observação'), {
      target: { value: ' ok ' },
    });
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'complete',
      step: 'a',
      token: 't1',
      note: 'ok',
      values: { n: '10', d: '2026-12-01', l: 'oi', c: 'B', x: true },
    });
  });

  it('começa com os valores iniciais da etapa e não manda o campo apagado', () => {
    const onAct = renderStep(
      openStep({
        fields: [
          { id: 'motivo', label: 'Motivo', type: 'text', required: false },
          { id: 'obs', label: 'Outro', type: 'text', required: false },
        ],
        initialValues: { motivo: 'Compra acima de 1000', obs: 'x' },
      }),
    );

    expect((screen.getByLabelText('Motivo') as HTMLInputElement).value).toBe(
      'Compra acima de 1000',
    );
    fireEvent.change(screen.getByLabelText('Outro'), { target: { value: '' } });
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith(
      expect.objectContaining({
        values: { motivo: 'Compra acima de 1000' },
        note: undefined,
      }),
    );
  });

  it('marca o campo obrigatório no rótulo', () => {
    renderStep(
      openStep({
        fields: [{ id: 'p', label: 'Parecer', type: 'text', required: true }],
      }),
    );

    expect(screen.getByLabelText('Parecer (obrigatório)')).toBeTruthy();
  });

  it('mostra o item do "para cada" no nome da ficha e informa o resultado pela ficha dele', () => {
    const onAct = renderStep(
      openStep({
        token: 't-2',
        step: 'conferir',
        kind: 'for-each',
        name: 'Conferir volume',
        waiting: 'activity',
        item: { index: 1, value: 'Caixa B' },
      }),
    );

    expect(
      screen.getByRole('region', { name: 'Conferir volume Item 2: Caixa B' }),
    ).toBeTruthy();
    fireEvent.click(button('Informar o resultado'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'activity-result',
      step: 'conferir',
      token: 't-2',
      values: {},
    });
  });

  it('mostra a instância da etapa que se repete no nome da ficha e conclui pela ficha dela', () => {
    const onAct = renderStep(
      openStep({
        token: 't-2',
        step: 'cotar',
        name: 'Cotar',
        repetition: { mode: 'parallel', number: 2, total: 3, item: 'Papel' },
      }),
    );

    expect(
      screen.getByRole('region', { name: 'Cotar Instância 2 de 3: Papel' }),
    ).toBeTruthy();
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith(
      expect.objectContaining({
        type: 'complete',
        step: 'cotar',
        token: 't-2',
      }),
    );
  });

  it('mostra a etapa que espera os outros caminhos, sem ações', () => {
    renderStep(openStep({ state: 'waiting', waiting: null, resolution: null }));

    expect(
      screen.getByText('Esperando os outros caminhos chegarem.'),
    ).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });
});

describe('SimulationStep com regra de exibição', () => {
  function choose(value: string): void {
    fireEvent.change(screen.getByLabelText('Tipo'), { target: { value } });
  }

  afterEach(() => {
    rulesLoad.stall = undefined;
  });

  it('mostra o campo conforme a resposta e não envia o que está oculto', async () => {
    const onAct = renderStep(openStep({ fields: CONDITIONAL_FIELDS }));
    await waitFor(() => expect(button('Concluir').disabled).toBe(false));

    choose('PJ');
    fireEvent.change(screen.getByLabelText('CNPJ (obrigatório)'), {
      target: { value: '11' },
    });
    choose('PF');
    expect(screen.queryByLabelText('CNPJ (obrigatório)')).toBeNull();
    choose('PJ');
    expect(
      (screen.getByLabelText('CNPJ (obrigatório)') as HTMLInputElement).value,
    ).toBe('11');
    choose('PF');
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith(
      expect.objectContaining({ values: { 'f-1': 'PF' } }),
    );
  });

  it('segura a conclusão enquanto as regras carregam', () => {
    rulesLoad.stall = 'pending';
    renderStep(openStep({ fields: CONDITIONAL_FIELDS }));

    expect(button('Concluir').disabled).toBe(true);
    expect(screen.getByText(/Carregando as regras/)).toBeDefined();
  });

  it('avisa a falha do carregamento e libera depois de tentar de novo', async () => {
    rulesLoad.stall = 'failed';
    renderStep(openStep({ fields: CONDITIONAL_FIELDS }));
    const retry = await screen.findByRole('button', { name: 'Tentar de novo' });
    expect(screen.getByRole('alert')).toBeDefined();
    expect(button('Concluir').disabled).toBe(true);

    rulesLoad.stall = undefined;
    fireEvent.click(retry);

    await waitFor(() => expect(button('Concluir').disabled).toBe(false));
  });
});

describe('SimulationStep com grupo', () => {
  it('mostra o que falta na linha antes de enviar e envia depois de corrigida', () => {
    const onAct = renderStep(
      openStep({
        fields: [
          {
            id: 'g',
            label: 'Sócios',
            type: 'group',
            required: true,
            fields: [
              { id: 's1', label: 'Nome', type: 'text', required: true },
              { id: 's2', label: 'Cota', type: 'number', required: false },
            ],
          },
        ],
        initialValues: { g: [{}, { s2: '10' }] },
      }),
    );

    fireEvent.click(button('Concluir'));

    expect(onAct).not.toHaveBeenCalled();
    expect(screen.getByRole('alert').textContent).toBe(
      'Preencha: Sócios, linha 2: Nome.',
    );
    expect(screen.getByText('Preencha este campo.')).toBeDefined();

    const second = screen.getByRole('textbox', {
      name: 'Sócios (obrigatório), linha 2, Nome',
    });
    fireEvent.change(second, { target: { value: 'Ana' } });
    expect(screen.queryByRole('alert')).toBeNull();
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'complete',
      step: 'a',
      token: 't1',
      values: { g: [{ s1: 'Ana', s2: '10' }] },
      note: undefined,
    });
  });
});

describe('SimulationStep com campo de arquivo', () => {
  it('não envia nada e responde com a referência fictícia', async () => {
    const onAct = renderStep(
      openStep({
        fields: [
          {
            id: 'a1',
            label: 'Contrato',
            type: 'file',
            required: true,
            file: { types: ['pdf'], maxBytes: 1000 },
          },
        ],
      }),
    );

    fireEvent.change(screen.getByLabelText('Contrato (obrigatório)'), {
      target: { files: [new File(['abc'], 'a.pdf')] },
    });

    await waitFor(() =>
      expect(screen.getByText('Arquivo enviado: a.pdf (3 B).')).toBeTruthy(),
    );
    expect(onAct).not.toHaveBeenCalled();
    fireEvent.click(button('Concluir'));

    expect(onAct).toHaveBeenCalledWith(
      expect.objectContaining({
        values: {
          a1: {
            fileId: '00000000-0000-4000-8000-000000000001',
            taskId: 'simulacao.1',
            name: 'a.pdf',
            mediaType: 'application/pdf',
            size: 3,
          },
        },
      }),
    );
  });
});
