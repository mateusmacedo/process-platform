# GH-295: relatório de decisões

Plano: [`GH-295-caches-de-dependencias.md`](./GH-295-caches-de-dependencias.md). Issue: [#295](https://github.com/mateusmacedo/process-platform/issues/295).

## O que o mantenedor decidiu

### Corrigir os dois problemas num PR só (29/12/2026, 11:29)

- **Questão**: corrigir o cache vazio do Go e o espaço ocupado pelo CodeQL agora, num PR só, com a regra "Esteira verde basta", que estava sem commit.
- **Resposta**: "sim".

### CodeQL em arquivo próprio (29/12/2026)

- **Questão**: a configuração padrão do CodeQL não tem ajuste de cache, e os caches dele somam 10,6 GB, acima do limite de 10 GB do repositório.
- **Opções**: 1) arquivo próprio, com o cache só lido no PR e gravado pela `main` uma vez por semana; perde: a lista de alertas da `main` atualiza uma vez por semana; 2) só limpar os caches de PR fechado: perde: a `main` continua gravando cópias e analisando tudo de novo; 3) deixar como está: perde: o espaço segue cheio.
- **Escolhida**: 1, a recomendada.
- **Fonte**: `gh api repos/.../code-scanning/default-setup` (só linguagens, regras, modelo de ameaça e runner) e `src/caching-utils.ts` do `github/codeql-action` (`none`, `restore`, `store` e `full`).

### CodeQL também no push da `main` (29/12/2026, 11:52, correção)

- **Questão**: o mantenedor apontou o aviso do CodeQL no PR #296: "Please specify an on.push hook to analyze and see code scanning alerts from the default branch". O assistente tinha tirado o push da `main` por achar que ele repetia a análise do PR.
- **O que estava errado**: no PR, o CodeQL só avalia as linhas alteradas ("Computing PR diff ranges", no log do PR #296). A análise do projeto inteiro é a da `main`.
- **Opções**: 1) voltar o push da `main`, só lendo o cache e sem a análise incremental, que gravava 450 MB por merge; perde: a análise do Java no PR passa de 145 para 289 segundos, em paralelo com a esteira; 2) reaproveitar na `main` o resultado do PR: ele é parcial e fecharia alertas que ainda existem; 3) manter só a rodada semanal: o aviso continua, e um alerta novo da `main` demora até uma semana para aparecer.
- **Escolhida**: 1.

## O que o assistente escolheu pelo caminho recomendado

### Quem grava o cache do Go e do Gradle (29/12/2026)

- **Questão**: o cache gravado num PR só serve ao próprio PR, e, desde a #283, a `main` pula os jobs que gravavam os dela.
- **Opções**: 1) um job da `main` que baixa e compila as dependências quando elas mudam: é o mais simples; perde: compila na `main` o que o PR já compilou, contra a regra de cada processo uma vez só; 2) o grupo do PR que compilou guarda as dependências num artefato, e a `main` só as grava no cache: nada é refeito; perde: um artefato a mais no PR que traz dependência nova; 3) cada job continua gravando o seu, como faziam o `setup-go` e o `setup-java`: foi o que deixou o cache do Go com 7 KB, gravado pelo `Format`.
- **Escolhida**: 2.

### Chave do cache (29/12/2026)

- **Questão**: o GitHub não regrava uma chave que já existe, e no PR só rodam os projetos afetados, então o primeiro a gravar pode ter só parte das dependências.
- **Opções**: 1) só o hash dos arquivos de trava: um cache parcial ficaria até a próxima mudança de dependência; 2) o hash dos arquivos de trava mais o hash da lista de dependências baixadas: quem baixou algo que faltava grava uma versão mais completa, e quem não baixou nada não grava; 3) aproveitar também o cache de travas anteriores: perde: as versões antigas se acumulam para sempre.
- **Escolhida**: 2.

### Travamento do grafo do Nx (29/12/2026, 14:33 UTC, escopo acrescentado)

- **Questão**: a primeira execução da `main` com a esteira da #283 (52540181055) falhou no grupo `painel`, sem teste reprovado: o `@nx/gradle` travou 10 minutos ao montar o grafo. O mesmo aconteceu em 26/12/2026, duas vezes. Com quatro jobs montando o grafo por execução, a chance aumentou.
- **Opções**: 1) só relançar quando acontecer: perde: a `main` fica vermelha sem defeito; 2) montar o grafo num passo só, com limite de 3 minutos, até três tentativas e as threads do Gradle no log: perde: não corrige a causa, que ainda não é conhecida; 3) trocar de versão do plugin: já é a última (0.1.27), e o deadlock conhecido ([nrwl/nx#36668](https://github.com/nrwl/nx/issues/36668)) foi corrigido em agosto.
- **Escolhida**: 2. O registro das threads serve para achar a causa na próxima vez que travar.
- **Fonte**: log do job 162555896171 e `exec-gradle.js` e `get-project-graph-lines.js` do `@nx/gradle` 24.1.1.

### Milestone da issue (29/12/2026)

- **Opções**: 1) reabrir a `Processo e ferramentas`, a mesma da #283; 2) a milestone `Operação assistida`, da outra sessão, que está planejada e sem trabalho começado.
- **Escolhida**: 1, porque a issue continua a #283.
