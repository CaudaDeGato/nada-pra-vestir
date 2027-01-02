# Nada Pra Vestir

App Android pessoal de guarda-roupa e styling (Kotlin + Jetpack Compose + Room/SQLite).

## Como instalar no celular

1. No celular, abra o Chrome e entre em **github.com/caudadegato/nada-pra-vestir/releases**.
2. Em **"Versão de teste"**, toque no arquivo **nada-pra-vestir-(versão).apk** para baixar.
3. Abra o arquivo baixado. Se o Android avisar sobre "fontes desconhecidas", toque em **Configurações** e ative **Permitir desta fonte** para o Chrome; volte e toque em **Instalar**.
4. Para atualizar, repita os passos: o app novo instala por cima, sem perder as peças.

Cada envio de código gera um APK novo automaticamente (aba **Actions** do GitHub); o que entra no `main` vai para a página de Releases.

## Trazer os dados do app antigo

O identificador do app no Android é `app.nadaparavestir`. Até a versão que está na Release **"App antigo"**, era outro, e para o Android são dois apps diferentes. Para levar tudo:

1. Instale o APK da Release **"App antigo"** por cima do app que já está no celular e use **Mais → Exportar tudo**.
2. Instale o APK da **"Versão de teste"** e use **Mais → Importar dados** com o ZIP.
3. Confira se veio tudo e só então desinstale o app antigo.

## Onde ficam os dados

- Banco SQLite `nada_pra_vestir.db` (dentro do app).
- Tabela `pecas`: os dados de cada peça.
- Tabela `imagens`: duas fotos WebP por peça (`recorte` sem fundo e `fundo` com o fundo original), guardadas como BLOB junto com o nome de arquivo (`nomeArquivo`).
- Tabelas `looks` e `look_pecas`: os looks salvos e quais peças cada um usa.
- Tabelas `registros` e `registro_pecas`: o que foi usado ou planejado em cada dia do calendário.
- Tabela `selfies`: de que dia é cada selfie. As fotos originais ficam fora do banco, em `files/selfies/`.
- **Mais → Exportar tudo** gera um ZIP com `imagens/*.webp`, `selfies/`, `pecas.json`, `pecas.csv`, `looks.json`, `looks.csv`, `calendario.json`, `calendario.csv`, `configuracoes.json`, uma cópia do banco e um LEIA-ME.
- **Mais → Importar dados** lê esse ZIP e troca tudo o que está no app pelo que está nele.

### Extrair as fotos direto do banco (emergência)

No Termux (ou qualquer computador com `sqlite3`):

```sh
sqlite3 nada_pra_vestir.db "SELECT writefile(nomeArquivo, dados) FROM imagens;"
```

## Fontes

Fredoka e Nunito, sob a SIL Open Font License 1.1 (textos em `app/src/main/assets/licencas`).
