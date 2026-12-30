import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { FieldInput } from '@/app/(painel)/processos/simulation-field-input';

import { NOT_CHECKED_HERE } from './field-check';
import type { GroupRow, StepField } from './fields';
import type { FileSender } from './file-sender';
import { GroupFieldInput } from './group-field-input';
import {
  checkKeyOf,
  type FieldCheckState,
  type FieldChecks,
} from './use-field-checks';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'block',
} as const;

const FIELD: StepField = {
  id: 'g',
  label: 'Sócios',
  type: 'group',
  required: false,
  fields: [
    { id: 's1', label: 'CNPJ', type: 'text', required: false, check: CHECK },
    { id: 's2', label: 'Notas', type: 'long-text', required: false },
    {
      id: 's3',
      label: 'Cidades',
      type: 'list',
      itemType: 'text',
      required: false,
    },
    {
      id: 's4',
      label: 'Contrato',
      type: 'file',
      required: false,
      file: { types: ['pdf'], maxBytes: 1000 },
    },
  ],
};

const REFERENCE = {
  fileId: 'file-1',
  taskId: 'r.t',
  name: 'a.pdf',
  mediaType: 'application/pdf',
  size: 3,
};

function textbox(name: string): HTMLElement {
  return screen.getByRole('textbox', { name });
}

/** A conferência em memória: o estado fica guardado pela célula conferida, como no hook de verdade. */
function fakeChecks() {
  const states = new Map<string, FieldCheckState>();
  const verify = vi.fn<FieldChecks['verify']>(({ field, values, cell }) => {
    states.set(checkKeyOf({ fieldId: field.id, cell }), {
      value: String(values[field.id] ?? ''),
      status: 'refused',
      message: CHECK.message,
    });
  });
  const checks: FieldChecks = {
    stateOf: (field, _values, cell) =>
      states.get(checkKeyOf({ fieldId: field.id, cell })),
    verify,
    refuse: vi.fn(),
    focus: null,
  };
  return { checks, verify };
}

describe('grupo: subcampos de texto longo, lista, arquivo e conferido', () => {
  it('dá a cada controle o nome "Grupo, linha N, campo"', () => {
    render(<GroupFieldInput field={FIELD} onChange={vi.fn()} />);

    expect(textbox('Sócios, linha 1, CNPJ')).toBeDefined();
    expect(textbox('Sócios, linha 1, Notas').tagName).toBe('TEXTAREA');
    expect(textbox('Sócios, linha 1, Cidades, item 1')).toBeDefined();
    expect(screen.getByLabelText('Sócios, linha 1, Contrato')).toBeDefined();
  });

  it('guarda o texto longo e os itens da lista na linha', () => {
    const onChange = vi.fn();
    render(<GroupFieldInput field={FIELD} onChange={onChange} />);

    fireEvent.change(textbox('Sócios, linha 1, Notas'), {
      target: { value: 'a\nb' },
    });
    fireEvent.change(textbox('Sócios, linha 1, Cidades, item 1'), {
      target: { value: 'Natal' },
    });

    expect(onChange).toHaveBeenLastCalledWith([{ s2: 'a\nb', s3: ['Natal'] }]);
  });

  it('envia o arquivo com o grupo, avisa o envio em curso e guarda a referência', async () => {
    const onChange = vi.fn();
    const onPendingChange = vi.fn();
    const sendFile = vi.fn<FileSender>(async () => ({
      ok: true,
      reference: REFERENCE,
    }));
    render(
      <GroupFieldInput
        field={FIELD}
        onChange={onChange}
        onPendingChange={onPendingChange}
        sendFile={sendFile}
      />,
    );

    fireEvent.change(screen.getByLabelText('Sócios, linha 1, Contrato'), {
      target: { files: [new File(['abc'], 'a.pdf')] },
    });

    await waitFor(() =>
      expect(onChange).toHaveBeenLastCalledWith([{ s4: REFERENCE }]),
    );
    expect(sendFile).toHaveBeenCalledWith(
      expect.objectContaining({ groupId: 'g', fieldId: 's4' }),
    );
    const cells = onPendingChange.mock.calls.map(([pending, cell]) => ({
      pending,
      cell: String(cell).split('/'),
    }));
    expect(cells.slice(-2).map(({ pending }) => pending)).toEqual([
      true,
      false,
    ]);
    expect(cells[0]?.cell[0]).toBe('g');
    expect(cells[0]?.cell[2]).toBe('s4');
  });

  it('confere a célula ao sair dela e o estado fica com a linha quando a de cima sai', () => {
    const { checks, verify } = fakeChecks();
    const rows: readonly GroupRow[] = [{ s1: '11' }, { s1: '22' }];
    render(
      <GroupFieldInput
        field={FIELD}
        initial={rows}
        checks={checks}
        onChange={vi.fn()}
      />,
    );

    fireEvent.blur(textbox('Sócios, linha 2, CNPJ'));

    const [call] = verify.mock.calls[0] ?? [];
    expect(call?.cell?.groupId).toBe('g');
    expect(call?.values).toEqual({ s1: '22' });

    fireEvent.click(screen.getByRole('button', { name: 'Remover linha 1' }));

    const remaining = textbox('Sócios, linha 1, CNPJ');
    expect((remaining as HTMLInputElement).value).toBe('22');
    const status = remaining.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(status)?.textContent).toContain(
      CHECK.message,
    );
  });

  it('avisa que não confere onde não há conferência', () => {
    render(
      <GroupFieldInput
        field={FIELD}
        checkNotice={NOT_CHECKED_HERE}
        onChange={vi.fn()}
      />,
    );

    expect(screen.getByText(NOT_CHECKED_HERE)).toBeDefined();
  });

  it('mostra na simulação os mesmos controles, com o aviso e o arquivo fictício', async () => {
    const onChange = vi.fn();
    render(
      <FieldInput field={FIELD} id="g" value={[{}]} onChange={onChange} />,
    );

    fireEvent.change(screen.getByLabelText('Sócios, linha 1, Contrato'), {
      target: { files: [new File(['abc'], 'a.pdf')] },
    });

    expect(screen.getByText(NOT_CHECKED_HERE)).toBeDefined();
    await waitFor(() =>
      expect(onChange).toHaveBeenLastCalledWith([
        { s4: expect.objectContaining({ name: 'a.pdf' }) },
      ]),
    );
  });
});

describe('grupo: recusa do serviço', () => {
  const rows: readonly GroupRow[] = [{ s1: '11' }, {}, { s1: '33' }];

  it('traduz o número da linha enviada, lista com alerta e leva o foco à primeira', () => {
    render(
      <GroupFieldInput
        field={FIELD}
        initial={rows}
        refused={[{ name: 'g/2/s1', message: CHECK.message }]}
        onChange={vi.fn()}
      />,
    );

    expect(screen.getByRole('alert').textContent).toBe(
      `Sócios, linha 3, CNPJ: ${CHECK.message}`,
    );
    expect(document.activeElement).toBe(textbox('Sócios, linha 3, CNPJ'));
    const cell = textbox('Sócios, linha 3, CNPJ');
    expect(cell.getAttribute('aria-invalid')).toBe('true');
    expect(textbox('Sócios, linha 1, CNPJ').getAttribute('aria-invalid')).toBe(
      null,
    );
  });

  it('mostra a recusa da linha inteira e a de lista e arquivo abaixo da célula', () => {
    render(
      <GroupFieldInput
        field={FIELD}
        initial={[{ s1: '11' }]}
        refused={[
          { name: 'g/1', message: 'Linha repetida.' },
          { name: 'g/1/s3', message: 'Cidade desconhecida.' },
        ]}
        onChange={vi.fn()}
      />,
    );

    const row = screen.getByRole('group', { name: 'Sócios, linha 1' });
    const described = row.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(described)?.textContent).toBe(
      'Linha repetida.',
    );
    const list = textbox('Sócios, linha 1, Cidades, item 1')
      .closest('fieldset')
      ?.parentElement?.closest('fieldset');
    const listError = list?.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(listError)?.textContent).toBe(
      'Cidade desconhecida.',
    );
  });
});
