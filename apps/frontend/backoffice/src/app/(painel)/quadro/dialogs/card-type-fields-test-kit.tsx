import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type {
  CardTypeFieldsRefusal,
  DefineCardTypeFieldsChange,
} from '../board-commands';
import type { CardFieldDefinition } from '../model/board';
import { CardTypeFieldsEditor } from './card-type-fields-editor';

export const VALUE: CardFieldDefinition = {
  name: 'valor',
  title: 'Valor',
  type: 'number',
  required: true,
};

export const STATE: CardFieldDefinition = {
  name: 'estado',
  title: 'Estado',
  type: 'string',
  options: ['Aberto', 'Fechado'],
  required: false,
};

/** O que o serviço simulado responde a cada gravação: a recusa, ou `undefined` quando grava. */
export type Answer = (
  change: DefineCardTypeFieldsChange,
) => CardTypeFieldsRefusal | undefined;

export const ACCEPT: Answer = () => undefined;

/** As gravações pedidas desde o último `renderEditor`, na ordem. */
export const sent: DefineCardTypeFieldsChange[] = [];

export interface RenderEditorParams {
  readonly initial?: readonly CardFieldDefinition[];
  readonly answer?: Answer;
  /** A resposta só sai quando a promessa termina. */
  readonly hold?: Promise<void>;
}

interface HarnessProps {
  readonly initial: readonly CardFieldDefinition[];
  readonly answer: Answer;
  readonly hold?: Promise<void>;
}

/** O editor sobre um tipo que troca os campos quando o comando grava, como o quadro faz com a resposta do serviço. */
function Harness({ initial, answer, hold }: Readonly<HarnessProps>) {
  const [fields, setFields] = useState(initial);
  return (
    <CardTypeFieldsEditor
      cardType={{ id: 't-1', name: 'Pedido', color: 'primary', fields }}
      commands={{
        defineCardTypeFields: async (change) => {
          sent.push(change);
          await hold;
          const refusal = answer(change);
          if (refusal === undefined) {
            setFields(change.fields);
          }
          return refusal;
        },
      }}
    />
  );
}

export function renderEditor(params: RenderEditorParams = {}): void {
  const { initial = [], answer = ACCEPT, hold } = params;
  sent.length = 0;
  render(<Harness initial={initial} answer={answer} hold={hold} />);
}

/** O formulário do campo, pelo título: "Novo campo" ou "Editar o campo <rótulo>". */
export function form(name = 'Novo campo') {
  return within(screen.getByRole('form', { name }));
}

export interface FormChange {
  readonly label: string;
  readonly value: string;
  /** O título do formulário; sem ele, o do campo novo. */
  readonly form?: string;
}

export async function change({
  label,
  value,
  form: formName,
}: FormChange): Promise<void> {
  fireEvent.change(form(formName).getByLabelText(label), {
    target: { value },
  });
  await act(() => Promise.resolve());
}

export async function click(name: string): Promise<void> {
  fireEvent.click(screen.getByRole('button', { name }));
  await act(() => Promise.resolve());
}

/** Os campos da última gravação pedida. */
export function lastFields(): readonly CardFieldDefinition[] {
  return sent.at(-1)?.fields ?? [];
}
