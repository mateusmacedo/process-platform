import {
  memberIssues,
  usesLimitIssues,
  wholeIssues,
} from './collaboration-issues';
import type { ProcessIssue } from './issues';

function issue(key: string, itemId?: string): ProcessIssue {
  return { key, message: key, severity: 'error', itemId };
}

const SOURCE = issue('message-flow-end-not-allowed:mf-1:sourceRef', 'mf-1');
const TARGET = issue('message-flow-end-not-allowed:mf-1:targetRef', 'mf-1');
const SAME_POOL = issue('message-flow-same-pool:mf-1', 'mf-1');
const PARTNER = issue('partner-unknown:p-1:partnerEntityRefs:pe-1', 'p-1');
const LIMIT = issue('version-uses-limit');
const ISSUES = [SOURCE, TARGET, SAME_POOL, PARTNER, LIMIT];

describe('problemas da colaboração', () => {
  it('separa as duas pontas do fluxo pela chave', () => {
    const params = { issues: ISSUES, id: 'mf-1' };

    expect(memberIssues({ ...params, member: 'sourceRef' })).toEqual([SOURCE]);
    expect(memberIssues({ ...params, member: 'targetRef' })).toEqual([TARGET]);
    expect(wholeIssues(params)).toEqual([SAME_POOL]);
  });

  it('acha o do parceiro na lista em que ele está', () => {
    const params = { issues: ISSUES, id: 'p-1' };

    expect(memberIssues({ ...params, member: 'partnerEntityRefs' })).toEqual([
      PARTNER,
    ]);
    expect(memberIssues({ ...params, member: 'partnerRoleRefs' })).toEqual([]);
    expect(wholeIssues(params)).toEqual([]);
  });

  it('acha o limite de conexões e parceiros, que é do processo inteiro', () => {
    expect(usesLimitIssues(ISSUES)).toEqual([LIMIT]);
  });
});
