# Pedido ao devops: projeto da lib da chave (passo 0 do pacote do acesso)

Leia as `acesso-regras.md` e as seções 1.1 a 1.5 e 7 do `../desenho-acesso.md`.

- Crie `packages/idempotency` como projeto Gradle e Nx, no padrão da lib vizinha mais recente (`packages/machine-client`), com `gradle.lockfile`, tags e dependências do `access` e do `access-core` só onde o desenho manda.
- Nenhum código de produção: os `.java` são do backend.
- Confira como a conta de administração do ambiente local é criada e se passa por rota do `access` que grava; diga no retorno, com `arquivo:linha`.
- Liste, com `arquivo:linha`, toda chamada de smoke que grava no `access`: é a entrada do passo 4.
