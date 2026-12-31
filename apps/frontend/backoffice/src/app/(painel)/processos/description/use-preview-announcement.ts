import { useEffect, useEffectEvent, useRef } from 'react';

import { useAnnouncement } from '@/shared/hooks/use-announcement';

import { addedPhrase, isBlock } from './block-phrases';
import type { ItemOrigin } from './model/materialize';

export interface PreviewAnnouncementParams {
  readonly origins: readonly ItemOrigin[];
  readonly finished: boolean;
}

/**
 * O resumo para o leitor de tela: os blocos que entraram a cada vez e o total no fim; ligações, campos e parâmetros não
 * viram frase.
 */
export function usePreviewAnnouncement({
  origins,
  finished,
}: PreviewAnnouncementParams): string {
  const { announcement, announce } = useAnnouncement();
  const known = useRef<ReadonlySet<string>>(new Set());
  const blocks = origins.filter(isBlock);
  const signature = blocks.map((block) => block.id).join(',');

  const speak = useEffectEvent(() => {
    const added = blocks.filter((block) => !known.current.has(block.id));
    known.current = new Set(blocks.map((block) => block.id));
    if (added.length > 0) {
      announce(added.map(addedPhrase).join(', '));
    }
  });
  const conclude = useEffectEvent(() => {
    if (blocks.length > 0) {
      announce(`Proposta pronta, com ${blocks.length} blocos.`);
    }
  });

  useEffect(() => {
    if (signature !== '') {
      speak();
    }
  }, [signature]);
  useEffect(() => {
    if (finished) {
      conclude();
    }
  }, [finished]);

  return announcement.text;
}
