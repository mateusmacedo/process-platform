# A esteira valida no GitHub desde o rascunho, e o Sonar fica em A sempre

Definição do mantenedor (23/12/2026, issue #133): a esteira completa roda no GitHub já com o PR em rascunho, e na máquina ficam só a checagem do que mudou e o que o GitHub não reproduz. Ela substitui a definição de 15/12/2026, que mandava rodar a esteira inteira na máquina antes do PR. As metas do [ADR 0015](../../docs/adr/0015-metas-de-qualidade-e-gate-obrigatorio.md) não mudam: **nada entra na `main` sem todos os checks verdes no último commit e todos os indicadores do Sonar em A**.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

**MOTIVO**: a mesma suíte rodava até quatro vezes por entrega (esteira local, `pre-push`, análise local do Sonar e CI). Em 14 horas de 22 e 23/12/2026, a trava de validação ficou ocupada 96% do tempo, com 808 minutos de execução e 2.604 de espera; no PR #132, a parte local levou 55 minutos, e o CI fez o mesmo em 13.

## Cada verificação executa uma vez só no ciclo

Definição do mantenedor (29/12/2026, issue #283): "cada processo/verificação deve executar apenas 1x dentro do seu ciclo, se já executa em um lugar DEFINITIVAMENTE NÃO IMPORTA A JUSTIFICATIVA NÃO DEVE RODAR EM OUTRO".

- **OBRIGATÓRIO**: teste, compilação, build, lint ou análise que já executa num job, num workflow ou numa etapa do ciclo não executa em outro. Quem precisa do resultado lê o que o primeiro guardou (artefato), como a `Análise` faz com a cobertura do `Checks`.
- **OBRIGATÓRIO**: o que passou no PR e está na `main` com o mesmo conteúdo está verificado. A esteira não repete (job `Conteúdo já verificado`), e o agente também não: não refaz na máquina a conferência que já passou.
- [O QUE FAZER]: antes de acrescentar um passo à esteira ou de rodar uma validação, procurar onde ela já executa e reaproveitar o resultado.
- [PROIBIÇÃO]: repetir uma verificação com outra opção (cobertura, por exemplo) em vez de juntar as duas numa execução só.
- **MOTIVO**: em 29/12/2026, os testes rodavam no `Checks` e de novo, com cobertura, na `Análise`; o Java era compilado duas vezes, o painel três, e a `main` refazia tudo o que o PR tinha acabado de provar. Só na `Análise`, eram mais de 10 minutos por push.

## Esteira verde basta: sem ensaio e sem conferência repetida

Definição do mantenedor (29/12/2026): "nada de ficar rodando novamente o que já foi feito, chega de preciosismo e perda de tempo"; "isso não pode acontecer nunca mais", e não só naquele dia. Vale para toda sessão, todo agente e toda entrega.

- **OBRIGATÓRIO**: a esteira verde no último commit é a prova. Com ela, o PR fica pronto e o merge é pedido na hora ou, já autorizado, é feito na hora.
- **OBRIGATÓRIO**: em mudança só de CI, de documentação ou de configuração do repositório, a esteira é a única verificação. A conferência no Floci, uma vez por entrega, cobre só o que a esteira não prova.
- [O QUE FAZER]: antes de rodar ou esperar qualquer coisa, responder: "que dúvida isto tira, e o resultado muda o meu próximo passo?". Sem resposta, não rodar. O risco que a esteira não cobre vai em uma linha no relato, e o mantenedor decide.
- [PROIBIÇÃO]: ensaiar ou simular o que a esteira ou o uso real vão mostrar; repetir a partir da `main` o que já foi provado na branch; conferir de novo, à mão, o que um check verde já conferiu; segurar o merge ou o relato por uma conferência que ninguém pediu.
- **MOTIVO**: em 29/12/2026, com o PR #274 já na `main`, o agente refez no Floci a conferência da borda, do BFF, da jornada e do tempo real; no mesmo dia, com o PR #284 verde, baixou os artefatos para ensaiar a junção da cobertura antes do merge. O mantenedor precisou interromper várias vezes.

## Código primeiro, verificação uma vez no fim

Definição do mantenedor (23/12/2026): "colocar todo o codigo na main e fazer as verificações apenas no final corrigindo de uma unica vez", e, no mesmo dia, "manter esse modo de trabalho de agora em diante".

- **OBRIGATÓRIO**: o código vem primeiro. O que já está pronto na mesma frente sai num PR só, com um `Closes #<n>` por issue, sem esperar o que ainda vai ser escrito. Não se valida issue por issue para só depois escrever a seguinte.
- **OBRIGATÓRIO** (definição do mantenedor, 24/12/2026): o PR não é um por issue. As issues de uma frente são agrupadas em pacotes, um PR por pacote, e o push sai quando o pacote está completo. **MOTIVO**: a esteira é onerosa; em 24/12/2026, quatro issues de apoio da entrega 13 saíram em quatro PRs, com uma esteira inteira para cada um e mais uma rodada para pôr o segundo em dia com a `main`.
- **OBRIGATÓRIO**: a conferência que depende do Floci (implantação, `smoke`, `flociTest` e o roteiro no navegador) roda uma vez por entrega, no fim, com o código todo já na `main`.
- **OBRIGATÓRIO** (definição do mantenedor, 24/12/2026): os containers do ambiente local ficam parados e sobem só quando há uso (a conferência no Floci, um teste de integração), descendo de novo em seguida. Parar é `docker stop` nos containers do projeto, sem remover container, volume nem imagem. **MOTIVO**: em 24/12/2026 o ambiente estava sempre de pé; o container principal usava um processador inteiro sem ninguém usar, e parar os 32 containers devolveu 4,5 GB de memória a uma máquina que estava saturada pelos agentes.
- **OBRIGATÓRIO**: o que a esteira ou a conferência final reprova é lido por inteiro e corrigido numa rodada só, com um push. Não se corrige e envia uma falha por vez.
- **O que não muda**: nada entra na `main` sem os checks verdes e o Sonar em A; `--no-verify` continua proibido; o PR tem no máximo 100 commits (rule `github-tracking`); uma validação pesada por vez na máquina (rule `agent-orchestration`); e o recurso só é dado por concluído depois da conferência final.
- **MOTIVO**: em 23/12/2026, com a esteira já no GitHub, quatro issues prontas ou quase prontas ainda esperavam umas pelas outras, cada uma com a sua rodada de testes, a sua implantação e a sua vez na trava.

## Sonar em A, sempre

- **OBRIGATÓRIO**: na `main`, no release e em todo PR que vai para o merge, o Sonar mostra:
  - quality gate `OK`;
  - as quatro notas em A: segurança, confiabilidade, manutenibilidade e revisão de hotspots, no código novo e no projeto inteiro;
  - cobertura de linhas e de ramos acima de 90% e duplicação de no máximo 3%, no código novo e no projeto inteiro;
  - nenhum achado aberto e nenhum hotspot a revisar.
- O job `Análise` do CI cobra essas metas no PR (`tools/sonar/check-pull-request.sh`) e na `main` (`tools/sonar/check-quality-gate.sh`).
- **OBRIGATÓRIO**: a `main` fora disso é a prioridade da sessão: o trabalho em andamento para até a correção (na causa, nunca marcando ou suprimindo, rule `ci-quality`) entrar na `main`. Ao começar uma sessão, confira a `main` (`get_project_quality_gate_status` e `search_sonar_issues_in_projects` com `branch: main`, ou `bash tools/sonar/check-quality-gate.sh main`).

## O que roda na máquina

- **OBRIGATÓRIO**, uma vez, antes do push do PR (e, nas correções, só o que elas tocam):

| O quê                       | Comando                                                                                                                                                              |
| --------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Formatação                  | `pnpm format:check`, `gofmt -l` nas pastas dos serviços Go e `./gradlew --no-daemon :<projeto>:spotlessApply` nos projetos Java alterados                             |
| Checagens de texto          | `node tools/ai/check-instructions.mjs`, `node tools/ai/check-floci-only.mjs` e `node tools/ai/check-legacy-name.mjs`                                                  |
| Workflows                   | `bash tools/lint-actions.sh`, quando mexeu em `.github/` ou no `renovate.json`                                                                                       |
| Referências, lint e tipos   | `pnpm nx sync:check`, `pnpm nx affected -t lint` e `-t typecheck`; o `pre-push` repete os dois últimos com o cache                                                   |
| Compilação                  | O código alterado e o de teste compilam: `./gradlew --no-daemon :<projeto>:testClasses` em Java e `go vet ./...` em Go; em TypeScript, o `typecheck` acima            |
| O que o GitHub não reproduz | O que depende do Floci, uma vez, no fim da entrega (seção acima)                                                                                                     |

- [PROIBIÇÃO]: rodar na máquina, antes do PR, testes, o `build` dos afetados, o e2e ou a análise do Sonar por rito. Eles rodam na máquina só para investigar uma falha do CI. O teste leve (um arquivo do Vitest ou o `go test` de um serviço) pode rodar enquanto se escreve, porque não passa pela trava.
- O que cada checagem ocupa da máquina (trava e `heavy-run`) está na rule `agent-orchestration`.

## O PR em rascunho

- **OBRIGATÓRIO**: o PR nasce em rascunho, assim que a mudança está completa e os itens acima passam (`node tools/ai/github/pr-create.mjs ... --draft`, com `--dry-run` antes). O push dispara todos os checks obrigatórios.
- O rascunho pode ficar vermelho. Espere a esteira terminar, leia todas as falhas, corrija cada uma na causa, com os testes ligados a ela rodados na máquina, e envie tudo num push só.
- **OBRIGATÓRIO**: `gh pr ready <n>` só com todos os checks verdes no último commit. Ele não repete a esteira, porque o commit é o mesmo.
- **OBRIGATÓRIO**: o merge continua exigindo os checks verdes no último commit e a branch em dia com a `main` (ruleset, ADR 0015). Com mais de uma frente aberta, a ordem dos merges é combinada antes, para não repetir a esteira de quem espera.
- Falha de infraestrutura do CI (Maven Central, tempo do runner) se resolve com `gh run rerun <id> --failed`, e não com um commit vazio.

## Force push na branch do PR

- Autorização permanente do mantenedor (23/12/2026): `git push --force-with-lease` na branch de trabalho **do próprio PR**, para pôr a branch em dia com a `main` por rebase ou para agrupar commits (rule `github-tracking`).
- [PROIBIÇÃO]: `--force` e `-f`; force push na `main`, em tag, ou em branch de outra pessoa ou de outra sessão; `--no-verify`.
- **MOTIVO**: a `main` exige a branch em dia, e com o PR aberto cedo cada merge de outra frente pede um rebase da branch já enviada.

## A análise do Sonar na máquina

- Serve para investigar um achado do CI antes de um novo push. O `tools/sonar/analyze-branch.sh` cobre só o delta da entrega (definição do mantenedor, 20/12/2026), pelo `heavy-run` com `HEAVY_RUN_MEM=6G`, a única exceção ao padrão de 4 GB (autorizada em 16/12/2026, porque o scanner roda a JVM e o Node juntos). O uso está no [guia da análise local](../../docs/guides/analise-local-do-sonar.md).
- O script lê o token do arquivo `~/.config/sonar/token` (permissão `600`, fora do repositório) ou da variável `SONAR_TOKEN`. O token nunca entra em arquivo versionado, em log nem na linha de comando.
