import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

import {
  createsIssueOrPr,
  decide,
  main,
  REASON,
} from './github-tracking-guard.mjs';

const SCRIPT = fileURLToPath(
  new URL('./github-tracking-guard.mjs', import.meta.url),
);

const bash = (command) => ({ tool_name: 'Bash', tool_input: { command } });

describe('createsIssueOrPr', () => {
  it.each([
    'gh issue create --title x --body y',
    'gh pr create --assignee @me --fill',
    'cd /repo && gh pr create --title x',
    'GH_TOKEN=x gh issue create -t x',
    'gh -R mateusmacedo/process-platform issue create -t x',
    '(gh pr create -t x)',
    'echo ok; command gh issue create -t x',
    'gh api repos/mateusmacedo/process-platform/issues -f title=x',
    'gh api --method POST /repos/o/r/pulls --input body.json',
    'gh api -X POST repos/o/r/pulls',
    "gh api graphql -f query='mutation { createIssue(input: {}) { issue { id } } }'",
    'gh api graphql -F query=@q.graphql -f q="createPullRequest"',
  ])('nega: %s', (command) => {
    expect(createsIssueOrPr(command)).toBe(true);
  });

  it.each([
    'gh issue view 21',
    'gh issue create --help',
    'gh pr create -h',
    'gh pr list --state open',
    'gh api repos/o/r/issues',
    'gh api -X GET repos/o/r/issues -f state=open',
    'gh api repos/o/r/issues/21/labels -f labels[]=Bug',
    'gh api -X PATCH repos/o/r/issues/21 -f state=closed',
    'gh api graphql -f query="query { viewer { login } }"',
    'node tools/ai/github/issue-create.mjs --title x',
    'node tools/ai/github/pr-create.mjs --issue 21',
    'git commit -m "document gh pr create"',
    'grep -rn "gh issue create" docs',
    undefined,
  ])('deixa passar: %s', (command) => {
    expect(createsIssueOrPr(command)).toBe(false);
  });
});

describe('decide', () => {
  it('nega com a orientação para os scripts', () => {
    expect(decide(bash('gh pr create -t x'))).toEqual({
      hookSpecificOutput: {
        hookEventName: 'PreToolUse',
        permissionDecision: 'deny',
        permissionDecisionReason: REASON,
      },
    });
  });

  it('não opina fora da ferramenta Bash nem em comando liberado', () => {
    expect(
      decide({ tool_name: 'Read', tool_input: { command: 'gh pr create' } }),
    ).toBeNull();
    expect(decide(bash('gh pr view 22'))).toBeNull();
    expect(decide(null)).toBeNull();
  });
});

describe('main', () => {
  it('devolve o JSON de negação ou nada', () => {
    expect(
      JSON.parse(main(JSON.stringify(bash('gh issue create -t x')))),
    ).toEqual(decide(bash('gh issue create -t x')));
    expect(main(JSON.stringify(bash('ls')))).toBe('');
    expect(main('não é JSON')).toBe('');
  });

  it('funciona como hook pela entrada padrão', () => {
    const denied = spawnSync(process.execPath, [SCRIPT], {
      input: JSON.stringify(bash('gh pr create -t x')),
      encoding: 'utf8',
    });
    expect(denied.status).toBe(0);
    expect(
      JSON.parse(denied.stdout).hookSpecificOutput.permissionDecision,
    ).toBe('deny');

    const allowed = spawnSync(process.execPath, [SCRIPT], {
      input: JSON.stringify(bash('gh pr view 22')),
      encoding: 'utf8',
    });
    expect(allowed.status).toBe(0);
    expect(allowed.stdout).toBe('');
  });
});
