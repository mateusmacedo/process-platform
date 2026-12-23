import { act, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import { TASK_ERROR_MESSAGES } from '@/shared/api/task-errors';
import type { FieldInputValue, StepField } from './fields';
import { FileFieldInput } from './file-field-input';
import type { FileAttempt, FileSender, SentFile } from './file-sender';
import { sampleFile } from './file-sender';

const field: StepField = {
  id: 'a1',
  label: 'Contrato',
  type: 'file',
  required: true,
  file: { types: ['pdf'], maxBytes: 10 },
};

interface HarnessProps {
  readonly send: FileSender;
  readonly pending?: boolean[];
}

function Harness({ send, pending }: Readonly<HarnessProps>) {
  const [value, setValue] = useState<FieldInputValue | undefined>();
  return (
    <FileFieldInput
      field={field}
      value={value}
      onChange={setValue}
      send={send}
      onPendingChange={(state) => pending?.push(state)}
    />
  );
}

function pick(file: File) {
  fireEvent.change(screen.getByLabelText('Contrato'), {
    target: { files: [file] },
  });
}

const pdf = new File(['abc'], 'a.pdf', { type: 'text/plain' });

describe('FileFieldInput', () => {
  it('envia ao escolher, mostra nome e tamanho e permite remover', async () => {
    const pending: boolean[] = [];
    render(<Harness send={sampleFile} pending={pending} />);

    await act(async () => pick(pdf));

    expect(screen.getByText('Arquivo enviado: a.pdf (3 B).')).toBeTruthy();
    expect(pending.at(-1)).toBe(false);
    fireEvent.click(
      screen.getByRole('button', { name: 'Remover o arquivo de Contrato' }),
    );
    expect(screen.queryByText(/Arquivo enviado/)).toBeNull();
  });

  it.each([
    ['a.txt', 'abc', TASK_ERROR_MESSAGES.file_type_not_accepted],
    ['a.pdf', 'abcdefghijk', TASK_ERROR_MESSAGES.file_too_large],
    ['a.pdf', '', 'O arquivo está vazio.'],
    [
      `${'a'.repeat(260)}.pdf`,
      'a',
      'O nome do arquivo passa de 255 caracteres.',
    ],
  ])('recusa %s antes de enviar', async (name, content, message) => {
    const send = vi.fn<FileSender>();
    render(<Harness send={send} />);

    await act(async () => pick(new File([content], name)));

    expect(screen.getByRole('alert').textContent).toBe(message);
    expect(screen.getByLabelText('Contrato').getAttribute('aria-invalid')).toBe(
      'true',
    );
    expect(send).not.toHaveBeenCalled();
  });

  it('tenta de novo com a mesma chave', async () => {
    const attempts: FileAttempt[] = [];
    const send: FileSender = async (attempt) => {
      attempts.push(attempt);
      return attempts.length === 1
        ? { ok: false, message: 'Sem conexão.', retry: true }
        : sampleFile(attempt);
    };
    render(<Harness send={send} />);
    await act(async () => pick(pdf));

    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' })),
    );

    expect(attempts.map((attempt) => attempt.key)).toEqual([
      attempts[0]?.key,
      attempts[0]?.key,
    ]);
    expect(screen.getByText(/Arquivo enviado/)).toBeTruthy();
  });

  it('não oferece nova tentativa na recusa definitiva', async () => {
    render(
      <Harness
        send={async () => ({ ok: false, message: 'Não.', retry: false })}
      />,
    );
    await act(async () => pick(pdf));

    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });

  it('descarta a resposta de uma escolha removida', async () => {
    let resolve: (sent: SentFile) => void = () => {};
    render(
      <Harness
        send={() =>
          new Promise((done) => {
            resolve = done;
          })
        }
      />,
    );
    await act(async () => pick(pdf));
    expect(screen.getByText(/Enviando a.pdf/)).toBeTruthy();

    fireEvent.click(
      screen.getByRole('button', { name: 'Remover o arquivo de Contrato' }),
    );
    await act(async () =>
      resolve({ ok: false, message: 'tarde', retry: false }),
    );

    expect(screen.queryByText('tarde')).toBeNull();
  });

  it('não deixa a resposta de um campo desmontado gravar nem soltar o envio', async () => {
    let resolve: (sent: SentFile) => void = () => {};
    const onChange = vi.fn();
    const pending: boolean[] = [];
    const view = render(
      <FileFieldInput
        field={field}
        value={undefined}
        onChange={onChange}
        send={() =>
          new Promise((done) => {
            resolve = done;
          })
        }
        onPendingChange={(state) => pending.push(state)}
      />,
    );
    await act(async () => pick(pdf));

    view.unmount();
    const calls = {
      change: onChange.mock.calls.length,
      pending: pending.length,
    };
    const sent = await sampleFile({ fieldId: 'a1', file: pdf, key: 'k' });
    await act(async () => resolve(sent));

    expect(pending.at(-1)).toBe(false);
    expect(pending).toHaveLength(calls.pending);
    expect(onChange).toHaveBeenCalledTimes(calls.change);
  });

  it('mantém o que já foi enviado quando a nova escolha é recusada', async () => {
    render(<Harness send={sampleFile} />);
    await act(async () => pick(pdf));

    await act(async () => pick(new File(['abc'], 'b.exe')));

    expect(screen.getByRole('alert').textContent).not.toBe('');
    expect(screen.getByText('Arquivo enviado: a.pdf (3 B).')).toBeTruthy();
  });

  it('leva o foco ao campo ao tentar de novo', async () => {
    render(
      <Harness
        send={async () => ({ ok: false, message: 'Falhou.', retry: true })}
      />,
    );
    await act(async () => pick(pdf));
    const retry = screen.getByRole('button', { name: 'Tentar de novo' });
    retry.focus();

    await act(async () => fireEvent.click(retry));

    expect(document.activeElement).toBe(screen.getByLabelText('Contrato'));
  });
});
