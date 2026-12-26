import { CButton } from '@coreui/react';
import { useId } from 'react';

import type { BlockData } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import { channelLabel } from '../model/fields';
import type { Update } from './field-controls';

const SENDS_NOTHING =
  'Estes textos vieram de uma versão anterior do editor e não enviam nada: quem envia é a mensagem ou a atividade escolhida.';

interface OldText {
  readonly field: 'recipient' | 'channel' | 'content';
  readonly text: string;
}

function oldTextsOf(data: BlockData): readonly OldText[] {
  const texts: readonly OldText[] = [
    { field: 'recipient', text: data.recipient ?? '' },
    { field: 'channel', text: data.channel ? channelLabel(data.channel) : '' },
    { field: 'content', text: data.content ?? '' },
  ];
  return texts.filter(({ text }) => text.trim() !== '');
}

export interface OldMessageTextsProps {
  readonly data: BlockData;
  readonly update: Update;
}

/**
 * O destinatário, o canal e o conteúdo que um rascunho antigo do envio de mensagem trouxe: só para ler e limpar. Sem
 * nenhum dos três, nada aparece.
 *
 * WHY: nenhum deles envia; oferecer o campo levava a pessoa a escolher um canal que não existe. O que já foi escrito
 * só sai do documento quando ela manda.
 */
export function OldMessageTexts({
  data,
  update,
}: Readonly<OldMessageTextsProps>) {
  const titleId = useId();
  const texts = oldTextsOf(data);
  if (texts.length === 0) {
    return null;
  }
  return (
    <section className="mb-3" aria-labelledby={titleId}>
      <h3 id={titleId} className="small fw-semibold mb-1">
        Textos antigos do envio
      </h3>
      <p className="small text-body-secondary mb-2">{SENDS_NOTHING}</p>
      <dl className="mb-0">
        {texts.map(({ field, text }) => (
          <div key={field} className="d-flex align-items-start gap-2 mb-2">
            <div className="flex-grow-1 text-break">
              <dt className="small">{FIELD_LABEL[field]}</dt>
              <dd className="mb-0">{text}</dd>
            </div>
            <CButton
              color="secondary"
              variant="outline"
              size="sm"
              aria-label={`Limpar ${FIELD_LABEL[field]}`}
              onClick={() => update({ [field]: undefined })}
            >
              Limpar
            </CButton>
          </div>
        ))}
      </dl>
    </section>
  );
}
