# ADR 0015: Metas de qualidade e gate obrigatório do SonarQube

- **Status**: Aceito
- **Data**: 2026-11-15

## Contexto

O [ADR 0013](./0013-analise-sonarqube-cloud.md) trouxe a análise do SonarQube Cloud, mas deixou o gate fora dos checks obrigatórios: um PR com o gate vermelho ainda podia entrar. A primeira análise da `main` mostrou nota E em segurança, D em confiabilidade e 56,6% de cobertura de linhas.

O dono do projeto definiu as metas e uma regra de conduta:

- todas as notas do Sonar em A, cobertura de linhas e de ramos acima de 90% e no máximo 3% de duplicação;
- nenhum contorno no Sonar: achado não é marcado como falso positivo nem como aceito, e regra não é desligada nem suprimida. A correção é sempre na causa, por mais simples que seja;
- histórico linear na `main`, preservando a data de autoria dos commits.

O plano gratuito do SonarQube Cloud não permite quality gate próprio: só o "Sonar way", que olha o código novo (cobertura mínima de 80%).

## Decisão

- **Metas cobradas no repositório**: cada projeto falha abaixo de 90% em linhas e ramos (thresholds do Vitest, `jacocoTestCoverageVerification` no Java e a checagem do Go no `tools/ci/check-go-coverage.sh`), como descreve a rule `testing-conventions`.
- **Cada verificação executa uma vez só no ciclo (29/12/2026, decisão do dono do projeto)**: se já executa em um lugar, não executa em outro.
  - No PR, três máquinas em paralelo (`Verificar (java)`, `(painel)` e `(demais)`) compilam e testam, com cobertura, cada projeto em um grupo só, e guardam o resultado em artefatos; o `Checks` resume as três, e a `Análise` só lê os artefatos. O CodeQL roda no PR, só nas linhas alteradas, e na `main`, no projeto inteiro: são análises diferentes, e não uma repetição. O cache das dependências do Go e do Gradle é gravado só pela `main`, com o que o PR já baixou e compilou. O painel é construído uma vez, na imagem de produção, e o e2e abre essa imagem.
  - Na `main`, o merge por rebase com a branch em dia deixa o mesmo conteúdo que o PR provou. O job `Conteúdo já verificado` (`tools/ci/proven-content.sh`) reconhece isso pela árvore do git e só aceita execução verde deste repositório; então `Format`, `Checks` e `E2E` são pulados, e a `Análise` junta a cobertura do PR à do commit anterior. O que não passou por um PR, como o commit de versão, roda uma vez, nos projetos afetados; sem a cobertura guardada (90 dias), em todos.
- **Gate do PR**: a `Análise` roda em todo PR, inclusive em rascunho, sem filtro de caminho, e espera o resultado do gate (`sonar.qualitygate.wait`). Depois, o `tools/sonar/check-pull-request.sh` cobra o que o gate gratuito deixa passar: notas A, cobertura do código novo acima de 90%, duplicação até 3%, nenhum achado aberto e nenhum hotspot a revisar, no commit da ponta do PR. Qualquer um deles reprova o job `Análise`. Até 23/12/2026, só a análise local cobrava essas metas no PR; com a esteira no GitHub desde o rascunho (issue #133), a cobrança passou para o CI.
- **Exceção documentada (11/12/2026, decisão do dono do projeto)**: a regra `docker:S8431` (imagem pela tag ou pelo digest, e não os dois) não vale neste repositório. O plano gratuito do SonarQube Cloud não deixa ligar ao projeto um perfil de qualidade próprio, nem torná-lo o padrão (conferido em 15/12/2026), por isso os achados dessa regra, e só dela, são marcados como aceitos, com um comentário que cita este ADR. Ela contradiz a rule `security`, que fixa a imagem base por `tag@digest`, a forma que o Renovate recomenda: o digest torna o build imutável e o tag deixa o Renovate abrir o PR de cada versão nova da imagem. Exceção nova só entra por decisão do dono do projeto, registrada nesta lista; fora dela, vale a regra de conduta acima.
- **Exceção documentada (29/12/2026, decisão do dono do projeto)**: o achado `terraform:S6258` na distribuição do CloudFront do módulo `edge-distribution`, e só ele, é marcado como aceito, com um comentário que cita este ADR. A regra pede o bloco `logging_config`, que é o do registro de acesso antigo, e não conhece a entrega nova (v2), que o módulo usa: por política, sem ACL no bucket, e sem a consulta do endereço, o `Referer` e os cookies. O registro existe, e um teste do módulo falha se a entrega sair. A regra continua valendo em todo o resto (balanceador, buckets e outra distribuição).
- **Metas gerais na `main`**: a cada push na `main` e na rodada semanal, o `tools/sonar/check-quality-gate.sh` confere o projeto inteiro: gate OK, notas A, cobertura acima de 90% e duplicação até 3%. O `release.yml` roda a mesma conferência, exigindo que a última análise seja do commit que vira versão.
- **Ruleset na `main`**: exige PR, os checks `Checks`, `E2E`, `Format`, `actionlint + pinning + renovate-config`, `Análise` e `PR rules` (as regras de issue e PR da rule `github-tracking`, com os PRs de bot de fora), com a branch em dia com a `main`, histórico linear, e bloqueia force push e remoção. O merge é só por rebase, o que preserva a data de autoria. A única exceção do ruleset são as deploy keys: o `release.yml` grava o commit de versão e as tags com a deploy key do secret `RELEASE_DEPLOY_KEY`, porque o GitHub não aceita o app GitHub Actions como exceção de ruleset em repositório de conta pessoal.
- **Exclusões que continuam**: os templates do gerador (não são código válido antes da geração), os assets de IA gerados pelo `nx configure-ai-agents`, e os arquivos de configuração e o Terraform fora da cobertura. Nenhuma exclusão serve para esconder um achado.

## Consequências

- **Ganhos**: a `main` não recebe código que derrube nota, cobertura ou duplicação, e nenhuma versão sai fora das metas.
- **Custos e riscos**: uma indisponibilidade do SonarQube Cloud bloqueia o merge e o release; cada push na `main` roda todos os testes com cobertura; não há mais force push na `main`, nem para o dono.
- **Gatilho de revisão**: plano pago do SonarQube Cloud (as metas viram um quality gate próprio) ou um release que precise publicar sem passar pela `main`.
