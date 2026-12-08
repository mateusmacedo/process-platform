import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type {
  CardTypeFieldsRefusal,
  DefineCardTypeFieldsChange,
} from '../catalog-changes';
import type { CardFieldDefinition } from '../model/card-field-types';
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

type Reply = Promise<CardTypeFieldsRefusal | undefined>;

/** As respostas das gravações pedidas desde o último `renderEditor`, na ordem. */
const replies: Reply[] = [];

/** O editor sobre um tipo que troca os campos quando o comando grava, como o quadro faz com a resposta do serviço. */
function Harness({ initial, answer, hold }: Readonly<HarnessProps>) {
  const [fields, setFields] = useState(initial);

  async function respond(change: DefineCardTypeFieldsChange): Reply {
    sent.push(change);
    await hold;
    const refusal = answer(change);
    if (refusal === undefined) {
      setFields(change.fields);
    }
    return refusal;
  }

  return (
    <CardTypeFieldsEditor
      cardType={{ id: 't-1', name: 'Pedido', color: 'primary', fields }}
      commands={{
        defineCardTypeFields: (change) => {
          const reply = respond(change);
          replies.push(reply);
          return reply;
        },
      }}
    />
  );
}

export function renderEditor(params: RenderEditorParams = {}): void {
  const { initial = [], answer = ACCEPT, hold } = params;
  sent.length = 0;
  replies.length = 0;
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

/** Muda um campo do formulário; a mudança vale na hora, sem gravar. */
export function change({ label, value, form: formName }: FormChange): void {
  fireEvent.change(form(formName).getByLabelText(label), {
    target: { value },
  });
}

/** Aciona um botão; o que só muda a tela (editar, cancelar, a validação do formulário) vale na hora. */
export function click(name: string): void {
  fireEvent.click(screen.getByRole('button', { name }));
}

/** Espera a resposta da gravação e a tela com ela. */
async function replyOnScreen(reply: Reply): Promise<void> {
  await act(async () => {
    await reply;
  });
}

/** Aciona um botão que grava os campos e espera a resposta dessa gravação. */
export async function save(name: string): Promise<void> {
  const repliesBefore = replies.length;
  click(name);
  const reply = replies.at(repliesBefore);
  if (reply === undefined) {
    throw new Error(`O botão "${name}" não pediu a gravação dos campos.`);
  }
  await replyOnScreen(reply);
}

/** Espera a resposta da última gravação pedida, depois que o teste solta a que segurou com `hold`. */
export async function lastReply(): Promise<void> {
  const reply = replies.at(-1);
  if (reply === undefined) {
    throw new Error('Nenhuma gravação dos campos foi pedida.');
  }
  await replyOnScreen(reply);
}

/** Os campos da última gravação pedida. */
export function lastFields(): readonly CardFieldDefinition[] {
  return sent.at(-1)?.fields ?? [];
}
