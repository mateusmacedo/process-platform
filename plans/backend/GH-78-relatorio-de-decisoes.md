# GH-78: relatório de decisões

Relatório da issue [#78](https://github.com/mateusmacedo/process-platform/issues/78), "Corrigir as arestas de ferramentas, esteira e configuração apontadas pelo Escoteiro", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-78-arestas-de-ferramentas.md](./GH-78-arestas-de-ferramentas.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                              | Escolha                                                                                                                                                                                  |
| ---------------- | ---------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                          | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                               |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 2, com #83, #79, #81 e #80 (prova no Floci e decisões do mantenedor) |
| 22/12/2026 00:05 | Item 3: o `sonar.yml` e o `analyze-branch.sh`        | Não unificar o `sonar.yml` e o `analyze-branch.sh`; documentar as diferenças                                                                                                             |
| 22/12/2026 00:05 | Item 5: a config de `ephemeral-refs`                 | Allowlist mínima de `ephemeral-refs`                                                                                                                                                     |
| 22/12/2026 00:05 | Item 7: a relação que faz um merge contar como falha | O PR só de documentação não conta como antecessor, e os dois PRs precisam de `area:*` em comum                                                                                           |
| 22/12/2026 00:05 | Item 9: as rotas `/access` no API Gateway do BFF     | Não declarar `/access` no API Gateway do BFF e corrigir o NOTE                                                                                                                           |
| 22/12/2026 00:05 | Item 10a: o `allowedDevOrigins` com `127.0.0.1`      | Manter o `allowedDevOrigins` e corrigir o WHY                                                                                                                                            |
| 22/12/2026 00:07 | Como seguir daqui em diante                          | Seguir até todas as issues entrarem na `main` pelos caminhos recomendados, registrando tudo, sem interromper mais a entrega com perguntas                                                |

## Escolhidas pelo caminho recomendado

### Como validar o lote (22/12/2026, 01:02)

- **Questão**: o lote mexe no `nx.json` (que marca todos os projetos como afetados), em scripts, em specs do `ai-instructions`, em `application.properties` e em Markdown, sem nenhum arquivo Java.
- **Opções**: 1) um único `heavy-run` com os specs que mudaram, o do gerador `service-java` e o `biome check --write`, mais as checagens baratas (`lint-actions.sh`, `check-instructions.mjs`, `check-floci-only.mjs`, `git grep '%dev'`); ganha: cobre o que mudou sem disputar a máquina, e é o que a rule `agent-orchestration` pede (cada agente roda só os testes do que mudou, uma vez); perde: o `affected` e a suíte inteira ficam para quem orquestra; 2) rodar também o Gradle (`spotlessApply` e testes dos 12 serviços); perde: nenhum `.java` muda, e as propriedades `%dev` não são lidas por nenhum teste; 3) rodar o `nx affected` completo; perde: o `nx.json` marca tudo, e a rule `agent-orchestration` reserva isso a quem orquestra.
- **Escolhida**: 1. **Fonte**: a rule `agent-orchestration` (validação); o retorno do agente de mapeamento (nenhum teste ativa o perfil `dev`).

### Item 1: como tirar o arquivo apagado da lista do `go-fmt-check.sh` (22/12/2026, 01:03)

- **Questão**: o `git ls-files --cached` lista o arquivo apagado do disco e ainda no índice, e o `gofmt -l` aborta nele.
- **Opções**: 1) um laço `while read -d ''` entre o `git ls-files` e o `xargs`, que só repassa o que existe no disco, com `if` e não `[[ -e ]] && printf`; ganha: uma lista só, sem segundo comando do git; perde: um laço de shell a mais; 2) `comm -23` entre `git ls-files --cached --others --exclude-standard` e `git ls-files --deleted`; ganha: sem laço; perde: exige ordenar as duas listas e tratar o separador nulo em duas pontas; 3) `git ls-files --no-deleted`; perde: não filtra (o mapeamento testou no git 2.53).
- **Escolhida**: 1, numa função com nome que diz o que faz. O `if` evita que um `&&` como último comando do laço devolva 1 e derrube o pipeline sob `set -o pipefail`. **Fonte**: a reprodução do mapeamento (`go-fmt-check.sh` saía com 123 e `lstat b.go: no such file or directory`) e `tools/go-fmt-check.sh:15`.

### Item 1: teste do script (22/12/2026, 01:03)

- **Questão**: nenhum `.sh` de `tools/` tem teste, e nenhuma fonte do repositório cobre teste de script de shell; o critério de aceite da issue pede "os testes dos scripts alterados".
- **Opções**: 1) um spec pequeno por `spawnSync` em `tools/ai/go-fmt-check.spec.mjs`, com repositório git temporário; ganha: regressão automática, no padrão que o `bash-guard.spec.mjs` e o `check-floci-only.spec.mjs` já usam; perde: o projeto `ai-instructions` passa a testar um script fora de `tools/ai`; 2) só a reprodução manual; perde: sem regressão e sem cumprir o critério de aceite.
- **Escolhida**: 1. O arquivo apagado é montado sem excluir nada: `git add` e depois renomear o arquivo no disco. **Fonte**: `tools/ai/vitest.config.mts` (inclui `*.spec.mjs`) e o critério de aceite da issue #78.

### Item 4: só a `BFF_URL` nos inputs do `build` (22/12/2026, 01:03)

- **Questão**: a mesma edição do `nx.json` pode incluir também a `NEXT_PUBLIC_INTEGRATION_EVENTS_ORIGIN`, que o painel lê no build (`app-config.ts`) e que também falta nos inputs.
- **Opções**: 1) só a `BFF_URL`, como a issue pede, e reportar a outra como achado do Escoteiro; ganha: escopo exato da issue (`AGENTS.md` da raiz: melhoria achada pelo caminho é reportada); perde: o mesmo defeito de cache fica aberto para a outra variável até a issue própria; 2) incluir as duas; perde: um item que a #78 não lista.
- **Escolhida**: 1, como a issue pede. **Fonte**: `apps/frontend/backoffice/next.config.js` (`bffRewrites()` lê `BFF_URL` no build), `nx.json` (filtro do plugin `@nx/next/plugin`) e o `AGENTS.md` da raiz, "Precedência e escopo".

### Item 6: `timeout-minutes: 10` no passo `Verificar sync` do `ci.yml` (22/12/2026, 01:03)

- **Questão**: qual limite de tempo dar ao passo, e se junta uma nova tentativa.
- **Opções**: 1) `timeout-minutes: 10`, o tempo do travamento citado na issue; ganha: falha cedo em vez de gastar até 30 minutos do job, sem cortar uma execução legítima (o máximo medido foi de 415 s, cerca de 6,9 minutos); perde: um travamento só é cortado depois de 10 minutos; 2) `timeout-minutes: 5`, a sugestão do mapeamento; perde: cortaria o pico legítimo de 415 s; 3) timeout mais nova tentativa em shell; perde: esconde o travamento, e a causa provável (o heap do daemon do Gradle no runner) já foi tratada no PR #96.
- **Escolhida**: 1, só no `ci.yml`; o `release.yml` repete o passo e fica como achado do Escoteiro. **Fonte**: `.github/workflows/ci.yml` (passo `Verificar sync`), a medição de 120 execuções do CI do retorno do agente de mapeamento (mediana de cerca de 17 s, máximo de 415 s) e a correção da crítica do mapeamento.

### Item 9: o NOTE do `serverless.yml` do BFF (22/12/2026, 01:04)

- **Questão**: depois da decisão do mantenedor de não declarar `/access` no API Gateway, o que o NOTE do `serverless.yml` diz sobre as rotas `/access`.
- **Opções**: 1) trocar "só no modo HTTP local" por "só no modo HTTP (o BFF em container no ECS do Floci, ADR 0050)", dizendo que a Lambda não as serve (ADR 0045); ganha: "local" deixa de ser lido como o `serverless-offline` ou o host, que a rule `floci-only` proíbe, e o texto bate com o `main.tf` do env `backoffice`; perde: nada além da troca de duas linhas; 2) acrescentar a rota `/access/{proxy+}` (opção B do mapeamento); perde: contradiz o ADR 0045 e o `main.tf`, que precisariam de emenda, e exige deploy e smoke no Floci; 3) não mexer no NOTE; perde: o texto "local" fica enganoso.
- **Escolhida**: 1; o `serverless.yml` não ganha rota nova. **Fonte**: a decisão do mantenedor de 22/12/2026 00:05 (item 9), `docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md` (a Lambda tem `/auth/*` e `/panel-api/v1/workspaces/{proxy+}`), `docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md` e o comentário do `infra/terraform/envs/local/backoffice/main.tf`.

### Item 10a: o WHY do `allowedDevOrigins` (22/12/2026, 01:04)

- **Questão**: o WHY do `next.config.js` diz que "o e2e local acessa por 127.0.0.1", e o e2e local abre o painel do Floci em `localhost` (ADR 0050).
- **Opções**: 1) manter a config e reescrever só o WHY: o `127.0.0.1` segue declarado porque o ADR 0006 manda, para quem abrir o dev server por esse endereço, e o e2e local não o usa; ganha: o ADR 0006 e o `AGENTS.md` do backoffice ficam intactos, e o comentário diz a verdade; perde: a config segue sem uso pelo e2e; 2) remover `allowedDevOrigins` e `e2eDevOrigins` e emendar o ADR 0006 e quatro citações; perde: a proteção de quem abrir por `127.0.0.1` e a prova no Floci de que o dev server não responde 403 em `/_next/*`; 3) não mexer em nada; perde: o WHY continua contradizendo o ADR 0050.
- **Escolhida**: 1, que é a decisão do mantenedor de 22/12/2026 00:05 (item 10a). **Fonte**: `docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md` (Decisão e Consequências) e `apps/frontend/backoffice/AGENTS.md`.

### Item 10a: o nome da constante `e2eDevOrigins` fica (22/12/2026, 01:04)

- **Questão**: com o WHY corrigido, a constante `e2eDevOrigins` do `next.config.js` continua com um nome que diz "e2e", e o e2e local não a usa.
- **Opções**: 1) manter o nome e reportar a troca como achado do Escoteiro; ganha: a entrega fica no que o mantenedor aprovou (corrigir o WHY); perde: o nome segue destoando do WHY até a issue própria; 2) renomear a constante junto; perde: é uma mudança de código que a decisão do mantenedor ("manter o `allowedDevOrigins` e corrigir o WHY") não cobre.
- **Escolhida**: 1. **Fonte**: a decisão do mantenedor de 22/12/2026 00:05 (item 10a) e o `AGENTS.md` da raiz ("Precedência e escopo").

### Item 8: o que sai do `%dev` e o que o comentário do worker passa a dizer (22/12/2026, 01:04)

- **Questão**: quais linhas `%dev` saem, e o que fazer com o comentário do `run-worker`, que manda subir "no host (modo dev)" com `temporal-address.sh`.
- **Opções**: 1) sair as 13 linhas `%dev` dos 12 `application.properties`, dos 3 templates do `service-java` e da skill `skill-error-handling`, manter as `%test`, e reescrever o comentário do worker para o caminho do Floci (o endereço e o namespace vêm do contrato SSM, e o Terraform do ECS os põe no container); ganha: nenhum serviço novo nasce com a linha morta, e a skill diz a verdade (nenhum perfil `dev` existe: o `build.gradle` recusa o `quarkusDev`, o `quarkusRun` e o `quarkusRemoteDev`, e a rule `floci-only` proíbe subir no host); perde: um escopo maior (gerador e skill), coberto pela decisão do mantenedor de 22/12/2026 00:07 (seguir pelos caminhos recomendados) e pela recomendação do retorno do agente de mapeamento ("incluir"); 2) só os 12 `application.properties`; perde: o gerador e a skill reintroduzem o `%dev` no próximo serviço; 3) deixar a `%dev.run-worker.temporal.namespace=playground-local` por ser de outra natureza; perde: é a mesma linha morta, e o namespace não tem valor padrão fora do perfil, porque o Floci o entrega pela variável `TEMPORAL_NAMESPACE`.
- **Escolhida**: 1. Os comentários "nos testes e no modo dev" dos Dev Services (`access`, `board`, `process`, `run` e `integration`) falam de outra propriedade e ficam; viram achado do Escoteiro. **Fonte**: `apps/backend/.agents/rules/services-java.md` (recusa o `quarkusDev`), `docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md`, `.agents/rules/floci-only.md`, `infra/terraform/envs/local/services/services.auto.tfvars` (`TEMPORAL_ADDRESS` e o namespace vêm do SSM) e a decisão do mantenedor de 22/12/2026 00:07, que manda seguir pela recomendação do retorno do agente de mapeamento (incluir os 3 templates e a skill).

### Item 7: como ler "`area:*` em comum" na taxa de falha de mudança (22/12/2026, 01:07)

- **Questão**: a decisão do mantenedor diz que o PR só de documentação não conta como antecessor e que os dois PRs precisam de `area:*` em comum; o #70 (documentação) e o #72 (correção) têm os dois `area:docs`, então "área em comum" lida ao pé da letra manteria a falha falsa.
- **Opções**: 1) a área em comum não conta o `area:docs` (a opção (c) da recomendação aprovada: "exigir `area:*` em comum, exceto `area:docs`"); ganha: o caso do #70 e do #72 deixa de contar, mesmo que o PR de documentação não leve a label `Docs`, e um PR de código que só toca documentação não se liga a outro pela área de documentação; perde: a correção de código ligada a um antecessor só pela área `docs` não conta (é o que se quer); 2) contar o `area:docs` como área; perde: o #70 e o #72 só deixariam de contar pela regra (b), e um PR de código com `area:docs` e uma correção qualquer com `area:docs` se ligariam sem relação; 3) exigir arquivo em comum; perde: uma consulta a mais por PR, e a decisão do mantenedor pede só `area:*`.
- **Escolhida**: 1. **Fonte**: a decisão do mantenedor de 22/12/2026 00:05 (item 7) e a recomendação do retorno do agente de mapeamento, "(b) + (c)", com o caso real do #70 (`Docs`, `area:infra`, `area:docs`) e do #72 (`Bug`, `area:tooling`, `area:ci`, `area:docs`), conferido com `gh pr view`.

### Item 7: o que é "PR só de documentação" e quantos antecessores se olham (22/12/2026, 01:07)

- **Questão**: como reconhecer o PR só de documentação, e se o antecessor continua sendo só o merge imediatamente anterior.
- **Opções**: 1) o PR com a label de tipo `Docs`, e o antecessor continua sendo o merge imediatamente anterior; ganha: usa só a label que o PR já traz (a label de tipo é obrigatória), sem consulta nova, e a função muda pouco; perde: um PR `Docs` que quebra algo (um exemplo errado num guia, por exemplo) deixa de contar, e um PR de documentação entre a mudança e a correção esconde a mudança; 2) olhar os arquivos do PR (todos em `docs/`, `plans/` ou `*.md`); perde: uma consulta a mais por PR; 3) procurar para trás o primeiro antecessor que não seja de documentação; perde: muda a definição além do que o mantenedor decidiu.
- **Escolhida**: 1; a janela de `FOLLOW_UP_HOURS` e o "merge imediatamente anterior" ficam como estão. A série histórica muda de definição a partir da próxima geração do relatório: o PR sem `area:*` (os anteriores à regra de labels de 07/12/2026) não se liga a nenhuma correção por esse caminho. **Fonte**: `tools/ai/github/metrics-calculate.mjs` (`failedMerges`), a regra de label de tipo obrigatória em `.agents/rules/github-tracking.md` e o texto da recomendação (b).

### Item 7: o que muda no teste (22/12/2026, 01:07)

- **Questão**: o teste `conta o merge com CI vermelho na main e o seguido de correção` espera o merge #3 como falha, e os PRs da fixture não têm label nenhuma.
- **Opções**: 1) dar às fixtures do #3 e do #4 a mesma `area:ci` (o #3 `Feature`, o #4 `Bug`), dar a mesma `area:ci` aos dois PRs do teste dos 7 dias, para o prazo continuar sendo o que decide, manter a asserção e acrescentar um caso por ramo novo (documentação como antecessor, sem área em comum, só `area:docs` em comum, antecessor sem label de área, área de código em comum); ganha: o teste antigo continua provando o caminho do CI vermelho e do seguido de correção, agora com a relação que a regra pede; 2) mudar a asserção para `[2]`; perde: o caminho "seguido de correção" ficaria sem caso positivo.
- **Escolhida**: 1. O teste só muda porque a regra mudou por decisão do mantenedor: a fixture antiga não tinha a relação que a regra nova exige. **Fonte**: `tools/ai/github/metrics-calculate.spec.mjs` (`changeFailureRate`) e a meta de 90,01% em linhas e ramos de `tools/ai/vitest.config.mts`.

### Item 5: a config de `ephemeral-refs` (22/12/2026, 01:08)

- **Questão**: quais globs entram na allowlist mínima, em que formato, e onde o arquivo mora.
- **Opções**: 1) `.agents/rules/ephemeral-refs.yml` só com `allowlist_globs` de `.agents/rules/**`, `**/AGENTS.md` e `tools/ai/**/*.spec.mjs`, os lugares que citam `plans/` de propósito (a rule `decision-report` e as fixtures de `check-floci-only.spec.mjs`); ganha: o gate segue valendo no código, e os globs foram conferidos com a função de casamento do plugin (`path_matches_globs`) contra caminho relativo e absoluto; perde: o falso positivo do padrão `\bplans/` em `migration-plans/` (rotas do `run`, do BFF, do painel e do e2e) continua, porque a config só estende a allowlist e não remove o padrão; 2) allowlist larga com os arquivos de rota do `migration-plans`; perde: desliga o gate no serviço `run` inteiro; 3) `severity: off`; perde: o gate do projeto inteiro (o `code-guardian` ignora a chave); 4) ajustar o padrão no plugin; perde: é configuração global do usuário, fora do repositório (rule `instruction-scope`).
- **Escolhida**: 1, como a decisão do mantenedor de 22/12/2026 00:05 (item 5); o arquivo mora em `.agents/rules/` porque `.claude/rules` é um link simbólico para essa pasta, e o hook lê `<projeto>/.claude/rules/ephemeral-refs.yml`. O ajuste do padrão no plugin (`(?<![\w-])plans/`) fica como pedido ao mantenedor, fora desta entrega. **Fonte**: `hooks/hygiene_common/config.py` e `rules/ephemeral-refs.yml` do plugin `mmda-flow` 0.4.9, e a decisão do mantenedor.

### Item 5: o `.agents/README.md` cita o arquivo de configuração (22/12/2026, 01:08)

- **Questão**: o `.agents/README.md` não prevê arquivo de configuração em `rules/`, e o `check-instructions.mjs` só lê os `.md` dali.
- **Opções**: 1) acrescentar uma linha ao bloco de estrutura do `.agents/README.md` dizendo que a raiz guarda a config do hook de higiene em `rules/`; ganha: o arquivo não fica órfão da documentação do escopo, e a lacuna se fecha onde a convenção mora (rule `conventions-first`, "Depois da decisão"); perde: um arquivo a mais no diff; 2) não mexer no README; perde: a lacuna continua, e a próxima pessoa não sabe por que há um `.yml` entre as rules.
- **Escolhida**: 1. **Fonte**: `.agents/README.md` ("Estrutura de um escopo"), `tools/ai/check-instructions.mjs` (lê só `*.md` das rules) e a rule `conventions-first`.
### Item 2: como o `bash-guard` trata o corpo do heredoc (22/12/2026, 01:09)

- **Questão**: o corpo de um heredoc com delimitador entre aspas é texto, mas o `bash-guard` o lê como comando, e um texto que só cita um comando de servidor entre crases é negado.
- **Opções**: 1) uma função nomeada, `withoutQuotedHeredocBodies`, que age no texto cru antes do `tokenize` (o `tokenize` reduz `<<'EOF'` a `<<EOF` e trata a crase e a quebra de linha como separadores) e tira o corpo do heredoc com delimitador entre aspas (`<<'X'`, `<<"X"`, `<<\X` e a variante `<<-` com tabulações), só quando existe a linha de fechamento e a linha do `<<` não tem um leitor de shell em nenhuma das palavras (`sh`, `bash`, `zsh`, `dash`, `eval`, `source`, `.`, `xargs`, `heavy-run`) nem termina em pipe; ganha: o corpo executado continua negado (o `bash <<'EOF'` e o `cat <<'EOF' | bash`), o heredoc sem aspas (cuja crase e `$()` executam de verdade) continua negado, e o comando depois da linha do delimitador continua lido; perde: um leitor de shell fora da lista (`ssh`, `su`, `sudo -s`) deixa o corpo escapar da checagem; 2) tirar o corpo só quando o programa da linha é um destino de texto conhecido (`cat`, `tee`, `git`, `gh`); ganha: falha fechada; perde: a lista fica incompleta (`jq`, `node -e`, `python`), e os falsos positivos que a issue quer tirar continuam nos programas fora dela; 3) tratar o heredoc dentro do `tokenize`; perde: o `tokenize` trabalha em uma linha por vez e não tem a linha de fechamento.
- **Escolhida**: 1. O risco aceito (um leitor de shell fora da lista) vale para quem escreve o comando por engano, e não contra quem quer burlar; o corpo de `ssh` e de `sudo -s` é executado fora da máquina ou por outro hook. O heredoc sem linha de fechamento não esconde o resto, para um `<<'X'` citado dentro de uma string não apagar as linhas seguintes. **Fonte**: `tools/ai/hooks/bash-guard.mjs` (`tokenize`, `commandsIn`), a reprodução do retorno do agente de mapeamento (`cat > nota.md <<'EOF'` com `next dev` entre crases era negado, e o `git commit -m "$(cat <<'EOF' ...)"` com `\"` no corpo também) e a rule `floci-only`.

### Item 2: o teste do `bash-guard` (22/12/2026, 01:09)

- **Questão**: como cobrir a função nova, já que a meta do projeto é 90,01% de linhas e ramos em `hooks/*.mjs` e o `bash-guard.spec.mjs` não tem nenhum caso de heredoc.
- **Opções**: 1) casos novos em `commandsIn` e em `blockedReasons`: o corpo entre crases em `<<'EOF'`, `<<"EOF"`, `<<\EOF` e `<<-'EOF'` com o delimitador indentado por tabulação passa; `bash <<'EOF'`, `cat <<'EOF' | bash` e o `heavy-run` continuam negando; o heredoc sem aspas com crase continua negando; o comando perigoso depois do delimitador continua negando; o heredoc sem fechamento não esconde o resto; o `<<<` não é heredoc; o commit com `\"` no corpo passa; ganha: um caso por ramo; 2) só o caso da issue; perde: os ramos de segurança (o que continua negando) ficam sem prova.
- **Escolhida**: 1, escrito com a ferramenta de escrita de arquivo, e não por heredoc de shell, porque o hook ativo da sessão negaria os próprios exemplos. **Fonte**: `tools/ai/vitest.config.mts` (meta de cobertura) e o retorno do agente de mapeamento (os casos que devem continuar negando).

### Item 3: onde documentar as diferenças entre o `sonar.yml` e o `analyze-branch.sh` (22/12/2026, 01:11)

- **Questão**: com a decisão de não unificar, em que documento a lista das diferenças mora, sem tocar o `analyze-branch.sh` (o cabeçalho é da #81) nem criar arquivo que a #81 cria.
- **Opções**: 1) uma seção nova no guia `docs/guides/desempenho-e-recursos.md` (política e limites da esteira), com a tabela das diferenças e um item no "Checklist ao mexer na esteira"; ganha: é onde quem mexe na esteira procura, e nenhum outro item do lote edita o arquivo; perde: o guia fala da esteira inteira, e não só do Sonar; 2) uma seção no ADR 0013, que define o workflow; ganha: fica junto da decisão do workflow; perde: um ADR descreve a decisão em vigor, e uma tabela de passos de teste é detalhe operacional que muda com o código; 3) o guia `docs/guides/analise-local-do-sonar.md`, que a #81 cria; perde: é arquivo de outro dono, e criá-lo aqui geraria conflito de adição nos dois lados; 4) um guia novo só para isso; perde: dois guias sobre a mesma análise.
- **Escolhida**: 1. A tabela cita o script sem número de linha, porque a #81 está editando o cabeçalho dele. A lista foi montada relendo os dois arquivos, e não copiada do mapeamento. **Fonte**: `.github/workflows/sonar.yml`, `tools/sonar/analyze-branch.sh`, `.agents/rules/local-ci-first.md` (o modo só delta e o limite de 6 GB), `docs/guides/desempenho-e-recursos.md` ("Checklist ao mexer na esteira") e a decisão do mantenedor de 22/12/2026 00:05 (item 3).

### Item 10b: o 500 do `board` depois do logout (22/12/2026, 01:11)

- **Questão**: o mapeamento só leu código e marcou "não reproduz"; a issue pede reconferir.
- **Opções**: 1) registrar como pendente de reconferência no Floci (login, logout, `GET` dos quadros e um pedido em voo no logout), sem rodar nada nesta rodada; ganha: deixa a execução no Floci para quem orquestra, na janela dela (rule `agent-orchestration`), e não afirma "não reproduz" sem ter rodado; perde: o item fica aberto; 2) fechar como "não reproduz" pela leitura do código; perde: é afirmar sem verificar, e o `plans/backend/09-relatorio-de-decisoes.md` já registra um 500 do `board` de causa não investigada; 3) rodar no Floci agora; perde: o e2e e a prova no Floci rodam uma vez por lote, com nenhum agente editando (rule `agent-orchestration`).
- **Escolhida**: 1. Pelo código, o 500 só aparece com um pedido já em voo no logout, porque o `AccessGrants` do `board` transforma qualquer falha do `access` em `IllegalStateException` (500) por desenho; se a reconferência der 500 por esse mapeamento, abre-se issue própria, porque mudar o mapeamento de erro é decisão da rule de tratamento de erros e do ADR 0033. **Fonte**: o retorno do agente de mapeamento (`AccessGrants.java` e o relé do BFF, que responde 401 sem chamar o `board` depois do logout).

### Item 10c: o container sem `--rm` do esboço de fitness functions (22/12/2026, 01:11)

- **Questão**: o esboço de `fitness-functions.md` abre o container com `docker run -d` sem `--rm`, e a rule `floci-only` fala em `docker run` sem `--rm`.
- **Opções**: 1) não corrigir e registrar a decisão: é a exceção `dockerRun` da lista `EXCEPTIONS` do `check-floci-only.mjs`, com o `WHY:` acima dela (o `--rm` apagaria o container antes do `docker inspect` do código de saída, feito depois do `docker stop`), coberta por `check-floci-only.spec.mjs`; ganha: a exceção já é decisão documentada do mantenedor, e o esboço só roda durante o teste; perde: o esboço segue com uma exceção; 2) trocar o `docker inspect` por `docker wait` com `--rm` e tirar a exceção; perde: muda um esboço que a issue não manda mudar, e a exceção é do mantenedor.
- **Escolhida**: 1. **Fonte**: `tools/ai/check-floci-only.mjs` (`EXCEPTIONS`), `tools/ai/check-floci-only.spec.mjs` e `.agents/rules/floci-only.md` ("Exceção só na lista `EXCEPTIONS`, com o motivo").

### Como dividir os commits (22/12/2026, 01:18)

- **Questão**: o lote toca 12 `application.properties` de seis serviços, o gerador, a skill, scripts, specs, o `nx.json`, o `ci.yml` e documentos; o `AGENTS.md` da raiz dá ao commit o escopo de um projeto Nx.
- **Opções**: 1) um commit por projeto Nx ou por escopo geral (`workspace`, `ci`, `tooling`, `docs`): o script de formatação do Go, o `bash-guard`, a métrica, o `ci.yml`, o `nx.json`, o painel, o BFF, a config de `ephemeral-refs`, o guia do Sonar, um commit por serviço Java para o `%dev` (`access`, `board`, `integration`, `process`, `run` e `task`, cada um com o consumidor e o worker da própria pasta), o gerador, a skill e, por último, o plano e o relatório; ganha: cada commit reverte sozinho e o escopo bate com o projeto (o `commitlint` confere o escopo pelos projetos do Nx); perde: cerca de vinte commits; 2) um commit só; perde: não reverte por item, e o escopo não bate com o projeto; 3) um por item da issue; perde: o item 8 atravessa seis projetos.
- **Escolhida**: 1. **Fonte**: `commitlint.config.mjs` (`scope-enum` pelos projetos do Nx e os escopos extras) e o `AGENTS.md` da raiz ("Git").

### O commit do `run` recusado pelo `commitlint` e refeito (22/12/2026, 01:22)

- **Questão**: o commit do `run` foi recusado pelo `commitlint` (uma linha do corpo passava de 100 caracteres), e o `git add` seguinte do `task` levou os arquivos do `run` para o commit do `task`.
- **Opções**: 1) desfazer o commit do `task` ainda local (`git reset --mixed HEAD~1`, sem tocar nos arquivos) e refazer os dois, um por projeto, com o corpo dentro do limite; ganha: o histórico mantém um commit por projeto, como o `AGENTS.md` da raiz pede; perde: nenhum dado, porque nada foi enviado ao remoto; 2) deixar os arquivos do `run` no commit do `task`; perde: o commit do `task` deixa de reverter sozinho, e a mensagem mente sobre o conteúdo.
- **Escolhida**: 1. Os próximos commits conferem o `git status` do que está no índice antes de cada `git commit`. **Fonte**: a saída do `commitlint` (`body-max-line-length`) e `git show --stat` do commit refeito.

### Item 2: o leitor de shell em qualquer palavra da linha (22/12/2026, 01:27)

- **Questão**: a primeira versão da função só olhava o programa de cada comando da linha do `<<`, e o corpo passava a ser tirado em casos que a regra antiga negava: `sudo -u root bash <<'EOF'`, `env -i bash <<'EOF'`, `nice -n 5 sh <<'EOF'`, `if true; then bash <<'EOF'` e `cat <<'EOF' |` com o `bash` na linha de baixo (o shell lê o corpo e executa).
- **Opções**: 1) manter o corpo quando qualquer palavra da linha é um leitor de shell, ou quando a linha termina em pipe; ganha: nenhum desses casos escapa, e o erro cai para o lado seguro (um `cat <<'EOF' > bash` mantém o corpo, e a negação sai por engano); perde: um falso positivo raro, de um arquivo chamado como um shell; 2) seguir os prefixos com opção (`sudo -u`, `env -i`, `nice -n`) um a um; perde: a lista de prefixos e de opções nunca fecha, e a palavra-chave (`then`, `do`) fica de fora; 3) manter o que estava; perde: o guarda deixa de negar o que negava.
- **Escolhida**: 1, com um caso de teste por forma. O corpo de um leitor fora da lista (`ssh`, `su`) segue fora da checagem, como registrado na primeira entrada deste item. **Fonte**: a revisão do trabalho (casos reproduzidos contra a função) e `tools/ai/hooks/bash-guard.mjs` (`programStart` para nos prefixos com opção).

### O spec do `go-fmt-check.sh` fora do projeto dele no Nx (22/12/2026, 01:27)

- **Questão**: o `go-fmt-check.sh` mora em `tools/`, e o spec dele mora em `tools/ai`, no projeto `ai-instructions`; o `inputs` do `test` desse projeto só enxerga a pasta dele, então uma mudança só no script não invalida o cache nem afeta o projeto no `nx affected`.
- **Opções**: 1) deixar como está e reportar o achado ao mantenedor, com a correção possível (um `inputs` do `test` com `{workspaceRoot}/tools/go-fmt-check.sh`, conferido com `nx show project`); ganha: não mexe na configuração do Nx sem poder conferir a semântica do `nx affected` para entradas fora do projeto; perde: o spec só roda quando algo em `tools/ai` muda, até a correção; 2) acrescentar o `inputs` agora; perde: não consegui provar, só lendo, que o `affected` considera a entrada; 3) mover o script para `tools/ai`; perde: o `ci.yml`, o `release.yml` e o alvo `lint` dos serviços Go o chamam por `tools/go-fmt-check.sh`.
- **Escolhida**: 1; fica como achado do Escoteiro. **Fonte**: `tools/ai/vitest.config.mts` (`include`), `nx.json` (`namedInputs`: `default` é a pasta do projeto) e `tools/ai/project.json`.

### A segunda rodada de validação (22/12/2026, 01:27)

- **Questão**: depois da correção do guarda, o que rodar de novo.
- **Opções**: 1) só `hooks/bash-guard`, `check-floci-only` (que chama `commandsIn`) e o `biome check --write` dos arquivos que mudaram, pela trava e pelo `heavy-run`; ganha: cobre o que mudou, e os outros specs não leem esse código; 2) repetir tudo; perde: a rule `agent-orchestration` proíbe a validação repetida a cada edição, e os outros specs não leem esse código.
- **Escolhida**: 1. A cobertura mínima de 90,01% (`VITEST_COVERAGE`), o Gradle e o `nx affected` não rodam: a cobertura se confere sobre o projeto inteiro, e o resto é de quem orquestra. **Fonte**: `tools/ai/vitest.config.mts` e a rule `agent-orchestration`.
