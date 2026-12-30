# Pedido: corrigir na causa os achados do Sonar no PR #367

A lista está em `../sonar-367.md`, por regra, com arquivo e linha. Leia antes `regras-comuns.md`.

- **backend**: os achados de Java fora de `src/test`. Retorno em `../retornos/sonar-backend-322.md`.
- **qa**: os achados de Java dentro de `src/test`. Retorno em `../retornos/sonar-qa-322.md`.
- Os scripts (`javascript:*` e `shell:*`) são de quem orquestra.

## O que entregar

Cada achado resolvido na causa, sem mudar comportamento, contrato, linha de log nem medida. Nome que muda, muda em todos os usos, inclusive nos do outro papel: combine pelo retorno, dizendo o nome antigo e o novo, e deixe o arquivo do outro papel como está. Se um nome público de `src/main` tiver uso em teste, o qa o ajusta depois.

- Teste sem verificação (`S2699`) ganha a verificação do que ele diz provar, e não uma qualquer.
- `S5778`: o que pode lançar antes sai do bloco verificado, para a falha provada ser a da chamada certa.
- Construtor com muitos parâmetros (`S107`): agrupe pelo que os parâmetros são no domínio; confira como o vizinho resolveu.
- Achado que você julga errado vai para o retorno com o motivo. Não se suprime nem se marca (rule `ci-quality`), e não se troca o código por um contorno que só cala a ferramenta.

## Limites, e por quê

Gradle quem roda é quem orquestra. O retorno lista cada achado com o que mudou, os nomes trocados e as decisões.
