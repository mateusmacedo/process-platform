# Pedido ao backend: a etapa espera o acesso voltar (`run/worker`, entradas 29 e 62)

Leia antes `acesso-regras.md`, `regras-comuns.md`, `../retornos/acesso-backend-4.md` (seção 4.2), `../retornos/acesso-qa-5.md` inteiro e as entradas 29 e 62 do relatório da worktree GH-322.

## O que entregar

- A atividade distingue "não consegui perguntar" (rede, prazo, `401`, `429` e `5xx`) das recusas, e o workflow espera por ela com intervalo crescente, teto de 1 minuto e sem limite de tentativas. As outras falhas seguem com as 5 tentativas de hoje.
- Uma linha e uma medida por espera, no workflow, sem repetir no replay, e uma linha quando a espera acaba, com quanto durou.
- Execução antiga continua: o teste de replay com o histórico gravado passa.

Pronto quando os vermelhos do `InterpreterWorkflowAccessOutageTest` ficam verdes sem mudar teste.

## Limites, e por quê

- Só `apps/backend/run/worker/src/main` e, se for mesmo preciso, o `build.gradle` dele, com o motivo.
- Código de workflow é determinístico: relógio, log e medida só pelos meios do SDK que o repositório já usa.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/acesso-backend-5.md`, no formato de sempre, com o que ver em log e medida.
