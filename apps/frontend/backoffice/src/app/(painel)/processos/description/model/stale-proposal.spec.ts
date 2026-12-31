import { isStaleProposal, type ProposalBaseline } from './stale-proposal';

const REQUESTED: ProposalBaseline = {
  revisionNumber: 3,
  editorChange: 7,
  levelPath: ['sub-1'],
};

describe('isStaleProposal', () => {
  it('é atual com o mesmo estado', () => {
    const current = { ...REQUESTED, levelPath: ['sub-1'] };

    expect(isStaleProposal({ requested: REQUESTED, current })).toBe(false);
  });

  it.each<[string, Partial<ProposalBaseline>]>([
    ['revisão nova no servidor', { revisionNumber: 4 }],
    ['edição local', { editorChange: 8 }],
    ['volta à raiz', { levelPath: [] }],
    ['outro subprocesso', { levelPath: ['sub-2'] }],
    ['um nível abaixo', { levelPath: ['sub-1', 'sub-2'] }],
  ])('fica obsoleta com %s', (_title, change) => {
    const current = { ...REQUESTED, ...change };

    expect(isStaleProposal({ requested: REQUESTED, current })).toBe(true);
  });
});
