# Pedido ao revisor independente: pacote 1 (#322, #334 e #366)

Você não participou do trabalho. Desconfie: os retornos são afirmações a conferir, e não fatos.

Worktree: `.claude/worktrees/GH-322`. A mudança é `git diff origin/main` mais os arquivos novos (`git status --short -uall`). Os retornos estão em `../retornos/` e os desenhos em `../desenho-*.md`.

## O que fazer

1. Para cada retorno do pacote 1 (backend, qa, devops e correções), liste cada afirmação verificável (faz, protege, registra, testa, não muda) e confira no código. Resultado: confirmada, falsa, exagerada ou sem como conferir lendo, sempre com arquivo e linha.
2. Procure no código, sem se guiar pelos retornos: teste que passaria mesmo com a proteção desligada; afirmação afrouxada para passar; teste apagado ou ignorado; recusa que some em silêncio; corrida entre a conferência do espaço e a gravação; segredo ou texto de pessoa que sai em log, trace ou medida; permissão além da necessária no Terraform ou no `serverless.yml`; falha externa sem tempo limite; comentário que diz o que o código não faz.
3. Compare com as issues #322, #334 e #366 (`gh issue view <n> -R mateusmacedo/process-platform`, só leitura): cada critério de aceite tem código e teste? Aponte o que falta.
4. Para cada proteção nova, a sabotagem que a prova: arquivo, linha, troca e teste que deve falhar. Junte as já listadas nos retornos do qa, conferindo se a linha existe.

## Limites, e por quê

Só leitura do código. Nada de build, teste, `javac`, container ou git que muda estado: quem roda é quem orquestra, e a sua tarefa é dizer o que rodar. Se precisar de uma prova, peça; não a obtenha por outro caminho. Seus comandos são conferidos no registro.

## Retorno

`../retornos/revisor-pacote-1.md`, achados por gravidade, cada um com o cenário concreto de falha, arquivo e linha; depois a tabela de afirmações, a de critérios e a de sabotagens. Não invente achado para preencher: se uma parte está certa, diga que está e como conferiu.
