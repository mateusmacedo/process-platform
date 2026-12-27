import type { ProcessStart } from '@/shared/process/process-starts';

import { chosenStartText } from './binding-start-lines';

const STARTS: readonly ProcessStart[] = [
  { nodeId: 'loja', name: 'Loja', events: [] },
  { nodeId: 'site', name: 'Site', events: [] },
];

describe('o Início escolhido no vínculo', () => {
  it('diz o nome dele no desenho', () => {
    expect(chosenStartText({ startNodeId: 'site', starts: STARTS })).toBe(
      'Começa pelo Início "Site".',
    );
  });

  it('não diz nada quando a versão não o tem', () => {
    expect(chosenStartText({ startNodeId: 'sumiu', starts: STARTS })).toBe('');
  });
});
