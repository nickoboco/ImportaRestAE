# ImportaRestAE

> Plugin não oficial para **AutomationEdge Process Studio** (PS Framework v4 / Process Studio 8.5+) que importa comandos **cURL** e coleções **Postman v2.0 / v2.1** diretamente para steps **Advanced REST Client**.

*[Read in English below](#english)*

---

## Recursos (Português - Brasil)

- **Importação de cURL**: reconhece método HTTP, URL (incluindo `--globoff` e URLs com `{{variavel}}`), query params, headers, `--data` / `--data-raw`, flags como `-k` (ignorar verificação SSL), autenticação `Bearer` e conversão opcional `{{var}}` → `${var}`.
- **Importação de Postman Collection v2.0 / v2.1**:
  - Navega pastas aninhadas e converte variáveis `{{var}}` diretamente para `${var}` (sintaxe do Process Studio).
  - Suporta herança de autenticação da coleção/pasta (`Bearer`, `OAuth 2.0`, etc.).
  - Suporta corpos `raw` (JSON, etc.) e `urlencoded`.
  - Emite avisos quando houver scripts `prerequest` ou itens desabilitados que exijam atenção manual.
- **Integração no canvas e no menu Tools**:
  - Menu `Tools` / clique direito no fundo do workflow (**`ImportaRestAE: Importar Postman / cURL...`**) para criar novos steps **Advanced REST Client**.
  - Menu de contexto em um step **Advanced REST Client** existente (**`ImportaRestAE: Importar Postman / cURL neste step...`**) para atualizar a configuração preservando campos personalizados de saída.

## Instalação (usuário final)

### Opção 1 — Instalador automático (Windows)

1. Baixe o arquivo `importarestae-v<versão>.zip` na aba **[Releases](https://github.com/nickoboco/ImportaRestAE/releases)**.
2. Extraia o `.zip` em uma pasta temporária.
3. Feche o **AutomationEdge Process Studio** completamente.
4. Execute **`install.bat`** (ou via PowerShell: `powershell -ExecutionPolicy Bypass -File .\install.ps1 -ProcessStudioDir "C:\caminho\para\process-studio"`).
5. Abra o Process Studio novamente.

### Opção 2 — Instalação manual

1. Baixe `importarestae-v<versão>.zip` (ou `importarestae.jar`) em **[Releases](https://github.com/nickoboco/ImportaRestAE/releases)**.
2. Copie a pasta `ImportaRestAE` (contendo `importarestae.jar`) para dentro de:
   ```text
   <pasta-do-process-studio>\psplugins\ImportaRestAE\importarestae.jar
   ```
3. Caso tenha instalado a versão antiga (`AE-RestImporter`), remova a pasta `psplugins\AE-RestImporter`.
4. Reinicie o Process Studio.

> **Importante:** nunca substitua o `importarestae.jar` com o Process Studio aberto. Feche o programa antes de instalar ou atualizar.

## Como compilar a partir do código-fonte

### Pré-requisitos

- **JDK 21** (`javac` / `jar` disponíveis no `JAVA_HOME` ou `PATH`)
- Instalação local do **AutomationEdge Process Studio** (usada apenas em tempo de compilação para resolver `lib\*` e `libswt\win64\*`; as bibliotecas proprietárias não fazem parte deste repositório)

### Build + deploy local

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -ProcessStudioDir "C:\caminho\para\process-studio"
```

Ou definindo a variável `PROCESS_STUDIO_HOME` e gerando também o `.zip` de release:

```powershell
$env:PROCESS_STUDIO_HOME = "C:\caminho\para\process-studio"
powershell -ExecutionPolicy Bypass -File .\build.ps1 -CreateReleaseZip
```

Os artefatos gerados ficam em `build\importarestae.jar` e `build\release\importarestae-v1.0.0.zip`.

## Estrutura do projeto

```text
ImportaRestAE/
├── src/com/automationedge/ps/plugins/importarestae/
│   ├── ArcStepBuilder.java                  # Constrói/atualiza StepMetaInterface do Advanced REST Client
│   ├── CurlParser.java                      # Parser de comandos cURL
│   ├── ImportedRequest.java                 # Modelo normalizado de requisição HTTP
│   ├── PostmanParser.java                   # Parser de Postman Collection v2.0/v2.1 + Environment
│   ├── ImportaRestAEDialog.java             # Interface SWT de importação
│   ├── ImportaRestAESpoonPlugin.java        # Entrada no menu Tools e fundo do canvas
│   └── ImportaRestAEStepMenuExtension.java  # Menu de contexto no step Advanced REST Client
├── test/
│   └── ImportaRestAETest.java               # Testes de descoberta, parsing Postman/cURL e XML round-trip
├── build.ps1                                # Compilação, empacotamento JAR/ZIP e deploy local
├── install.ps1 / install.bat                # Instalador para usuários finais
└── LICENSE                                  # Licença MIT
```

## Aviso Legal

Este projeto é independente, open source e não oficial — não possui vínculo, patrocínio ou manutenção pela AutomationEdge.

---

## English

> Unofficial plugin for **AutomationEdge Process Studio** (PS Framework v4 / Process Studio 8.5+) that imports **cURL** commands and **Postman v2.0 / v2.1** collections directly into **Advanced REST Client** steps.

### Features

- **cURL import**: parses HTTP method, URL (including `--globoff` and `{{var}}` templates), query parameters, headers, `--data` / `--data-raw`, `-k` (skip SSL verification), `Bearer` auth, and `{{var}}` → `${var}` conversion.
- **Postman Collection v2.0 / v2.1**: traverses nested folders, converts `{{var}}` to `${var}`, inherits collection/folder auth (`Bearer`, `OAuth 2.0`), and warns about `prerequest` scripts or disabled items.
- **Studio integration**: available under `Tools` menu, workflow canvas background right-click, and existing `Advanced REST Client` step right-click menu.

### Quick Install

1. Download `importarestae-v<version>.zip` from **[Releases](https://github.com/nickoboco/ImportaRestAE/releases)**.
2. Extract it, close AutomationEdge Process Studio completely, and run `install.bat` (or copy `ImportaRestAE\importarestae.jar` into `<process-studio>\psplugins\ImportaRestAE\`).
3. Reopen Process Studio.

## Licença / License

Distribuído sob a licença [MIT](LICENSE).
