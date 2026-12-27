'use client';

import { CButton, CFormTextarea } from '@coreui/react';
import { useId, useState } from 'react';

const COPIED_TEXT = 'Envelope copiado.';
const COPY_FAILED_TEXT =
  'Não foi possível copiar. Selecione o texto e copie à mão.';

export interface EnvelopeParams {
  readonly messageName: string;
  /** O texto do exemplo, um objeto JSON. */
  readonly example: string;
}

/** O corpo que um sistema de fora manda para a entrada de eventos publicar a mensagem. */
export function envelopeText({ messageName, example }: EnvelopeParams): string {
  let values: unknown = {};
  try {
    values = JSON.parse(example);
  } catch {
    values = {};
  }
  return JSON.stringify({ messageName, values }, null, 2);
}

export function EnvelopeBox(props: Readonly<EnvelopeParams>) {
  const id = useId();
  const [status, setStatus] = useState('');
  const text = envelopeText(props);

  async function copy() {
    try {
      await navigator.clipboard.writeText(text);
      setStatus(COPIED_TEXT);
    } catch {
      setStatus(COPY_FAILED_TEXT);
    }
  }

  return (
    <div className="mb-2">
      <CFormTextarea
        id={id}
        readOnly
        rows={8}
        className="font-monospace small"
        label="Envelope para enviar a mensagem"
        value={text}
      />
      <CButton
        type="button"
        color="secondary"
        variant="outline"
        size="sm"
        className="mt-1"
        aria-label="Copiar o envelope"
        onClick={() => void copy()}
      >
        Copiar
      </CButton>
      <output className="d-block small text-body-secondary">{status}</output>
    </div>
  );
}
