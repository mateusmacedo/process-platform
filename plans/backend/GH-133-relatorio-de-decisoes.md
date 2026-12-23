# GH-133: relatório de decisões

Plano: [GH-133-esteira-no-github.md](./GH-133-esteira-no-github.md).

## O que o mantenedor decidiu

### Encurtar as validações (23/12/2026, 11:01)

- **Questão**: a espera por validações é a principal causa da demora das entregas; é preciso encurtá-la sem comprometer o que chega à `main`.
- **Opções**: 1) pacote completo: esteira e Sonar no GitHub desde o rascunho, `pre-push` sem testes, checagens leves fora da trava, cache do Nx corrigido e `--force-with-lease` na branch do próprio PR; perde: o PR pode ficar vermelho no rascunho; 2) o mesmo, sem force push: perde: cada frente segura o envio até a vez dela; 3) só corrigir o cache: ganha cerca de 27 dos 156 min de testes em 14 h, e a fila segue quase cheia.
- **Escolhida**: 1. Ela substitui as definições de 15/12/2026 (a esteira inteira na máquina antes do PR) e de 16/12/2026 (os workflows não rodam em rascunho).

## O que foi escolhido pelo caminho recomendado

### Dois PRs (23/12/2026, 11:02)

- **Questão**: o pacote junta a mudança da esteira, que é de configuração e texto, e a do cache do Nx, que ainda pede uma prova da causa.
- **Opções**: 1) um PR só; perde: a esteira espera pela investigação do cache; 2) duas issues e dois PRs.
- **Escolhida**: 2. **Por quê**: a esteira libera as duas frentes abertas assim que entrar. **Fonte**: medição do plano.

### Como o `gh pr ready` não repete a esteira (23/12/2026, 11:06)

- **Questão**: com os jobs rodando no rascunho, o `ready_for_review` os dispararia de novo no mesmo commit.
- **Opções**: 1) tirar o `ready_for_review` dos gatilhos: os checks ficam ligados ao commit e já valem para o ruleset; 2) manter o gatilho e pular os jobs quando o commit já tem check verde: perde: uma consulta a mais, e o check pulado conta como aprovado.
- **Escolhida**: 1. **Por quê**: sem código e sem check pulado. **Fonte**: ruleset da `main` (checks obrigatórios, branch em dia).

### Quem cobra zero achados no PR (23/12/2026, 11:05)

- **Questão**: no PR, o `sonar.yml` só espera o quality gate. Notas A, cobertura acima de 90% e nenhum achado aberto eram cobrados só pela análise local, que sai do rito.
- **Opções**: 1) o `sonar.yml` chama o `check-pull-request.sh` depois da análise; 2) manter a análise local só por essa conferência: perde: os 21 min que a mudança quer tirar.
- **Escolhida**: 1. **Por quê**: a `main` não perde nada, e o script já existe. O commit gravado pela análise do CI é o da ponta do PR, conferido no PR #132. **Fonte**: `sonar.yml` e `check-pull-request.sh`.

### Spotless no PR (23/12/2026, 11:06)

- **Questão**: o `spotlessCheck` rodava só no release; no PR, quem pegava Java fora do formato era o quadro local.
- **Opções**: 1) alvo a mais no `nx affected` do `Checks`; custa de 26 a 52 s sem cache; 2) continuar só na máquina.
- **Escolhida**: 1. **Por quê**: verificação que protege a `main` fica na esteira obrigatória. **Fonte**: guia de desempenho e recursos.

### O que é validação leve (23/12/2026, 11:10)

- **Questão**: rodadas de 1 a 2 min esperavam de 90 a 115 min na trava.
- **Opções**: 1) fora da trava só Biome, `node tools/ai/*` e Terraform; 2) também o `go test` de um serviço e um arquivo do Vitest, sempre pelo `heavy-run`, que limita a duas vagas e exige memória livre.
- **Escolhida**: 2. **Por quê**: o `heavy-run` já protege a memória, e a trava existe para o que é pesado. Gradle, build do Next, `tsc` do painel, suíte inteira e e2e continuam nela. **Fonte**: medição do plano; combinado entre as duas frentes.

### Nome da rule (23/12/2026, 11:10)

- **Questão**: a `local-ci-first` passa a dizer que a esteira roda no GitHub.
- **Opções**: 1) renomear; perde: ADRs, guias, scripts e planos a citam pelo nome; 2) manter o nome e reescrever o conteúdo e o título.
- **Escolhida**: 2. **Por quê**: o nome é só a chave; o título e o índice dizem o que ela é.

### Como validar este PR (11:06 de 23/12/2026)

- **Questão**: pela rule em vigor na `main`, a esteira inteira rodaria na máquina antes deste PR.
- **Opções**: 1) seguir a rule antiga; perde: cerca de uma hora de fila para uma mudança sem código de produto; 2) aplicar já o fluxo aprovado: checagens leves na máquina e o próprio rascunho como prova.
- **Escolhida**: 2. **Por quê**: o mantenedor aprovou o fluxo, e o PR roda com os workflows da própria branch, o que prova os critérios da issue. **Fonte**: aprovação das 11:01.

### O check cancelado que bloqueia o merge (23/12/2026, 11:22)

- **Questão**: com todos os checks verdes, o PR #135 ficou bloqueado. A abertura dispara eventos de título, label, milestone e responsável em 4 s, e o `cancel-in-progress` do `PR rules` cancelou duas execuções já com o check criado. O GitHub mantém o check cancelado no commit, e o ruleset o conta. Antes, o rascunho pulava o job, e isso não aparecia.
- **Opções**: 1) reexecutar as canceladas à mão em cada PR: perde: passo manual em toda entrega; 2) `cancel-in-progress: false`: a execução em curso termina e lê o estado atual do PR; das que esperam, fica só a última, e as outras saem sem deixar check; 3) tirar os eventos de label e milestone: perde: a correção do registro não atualiza o check.
- **Escolhida**: 2. **Por quê**: resolve na causa, sem passo manual. **Fonte**: `statusCheckRollup` do commit `71f86ccd9`: das sete execuções canceladas, só as duas que já rodavam deixaram check.
