import { countIssues, declarationIssues, isDeclarationIssue } from './issues';

describe('countIssues', () => {
  it('separa erros de avisos', () => {
    expect(
      countIssues([
        { key: 'a', severity: 'error', message: 'A' },
        { key: 'b', severity: 'warning', message: 'B' },
        { key: 'c', severity: 'warning', message: 'C' },
      ]),
    ).toEqual({ errors: 1, warnings: 2 });
  });
});

describe('problemas das definições', () => {
  const issue = {
    key: 'item-property-title:i.campo',
    code: 'item-property-title',
    severity: 'error' as const,
    itemId: 'i.campo',
    message: 'm',
  };

  it('separa os problemas sem bloco, ligação nem raia e os de cada definição', () => {
    const issues = [
      issue,
      { ...issue, key: 'n', nodeId: 'n' },
      { ...issue, key: 'o', itemId: 'outro' },
    ];

    expect(isDeclarationIssue(issues[1])).toBe(false);
    expect(declarationIssues(issues, 'i')).toEqual([issue]);
    expect(declarationIssues(issues, 'outro')).toHaveLength(1);
  });
});
