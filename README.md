# AE-RestImporter

Plugin para **AutomationEdge Process Studio** (PS Framework v4 / Process Studio 8.5+) que importa comandos **cURL** e coleções **Postman v2.1** (com arquivo opcional de **Environment**) diretamente para steps **Advanced REST Client**.

## Funcionalidades

- **Importação de cURL**: reconhece método HTTP, URL, query params, headers, `--data` / `--data-raw`, flags como `-k` (ignorar verificação SSL) e autenticação `Bearer`.
- **Importação de Postman Collection v2.1**:
  - Navega pastas aninhadas e converte variáveis `{{var}}` para `${var}` (ou substitui pelos valores do Postman Environment carregado).
  - Suporta herança de autenticação da coleção/pasta (`Bearer`, `OAuth 2.0`, etc.).
  - Suporta corpos `raw` (JSON, etc.) e `urlencoded`.
  - Emite avisos quando houver scripts `prerequest` ou itens desabilitados que exijam atenção manual.
- **Integração no canvas e no menu Tools**:
  - Menu `Tools` / clique direito no fundo do workflow (`Importar Postman / cURL...`) para criar novos steps **Advanced REST Client**.
  - Menu de contexto em um step **Advanced REST Client** existente (`Importar Postman / cURL neste step...`) para atualizar a configuração preservando campos personalizados de saída.

## Instalação (usuário final)

### Opção 1 — Instalador automático (Windows)

1. Baixe o arquivo `AE-RestImporter-v1.0.0.zip` na página de [Releases](https://github.com/nickoboco/ae-rest-importer/releases).
2. Extraia o `.zip` em uma pasta temporária.
3. Feche o **AutomationEdge Process Studio** completamente.
4. Execute **`install.bat`** (ou via PowerShell: `powershell -ExecutionPolicy Bypass -File .\install.ps1 -ProcessStudioDir "C:\caminho\para\process-studio"`).
5. Abra o Process Studio novamente.

### Opção 2 — Instalação manual

1. Baixe `AE-RestImporter-v1.0.0.zip` (ou `ae-rest-importer.jar`) em [Releases](https://github.com/nickoboco/ae-rest-importer/releases).
2. Copie a pasta `AE-RestImporter` (contendo `ae-rest-importer.jar`) para dentro de:
   ```text
   <pasta-do-process-studio>\psplugins\AE-RestImporter\ae-rest-importer.jar
   ```
3. Reinicie o Process Studio.

> **Importante:** nunca substitua o `ae-rest-importer.jar` com o Process Studio aberto. Feche o programa antes de instalar ou atualizar.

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

Os artefatos gerados ficam em `build\ae-rest-importer.jar` e `build\release\AE-RestImporter-v1.0.0.zip`.

## Estrutura do projeto

```text
ae-rest-importer/
├── src/com/automationedge/ps/plugins/restimporter/
│   ├── ArcStepBuilder.java                 # Constrói/atualiza StepMetaInterface do Advanced REST Client
│   ├── CurlParser.java                     # Parser de comandos cURL
│   ├── ImportedRequest.java                # Modelo normalizado de requisição HTTP
│   ├── PostmanParser.java                  # Parser de Postman Collection v2.1 + Environment
│   ├── RestImporterDialog.java             # Interface SWT de importação
│   ├── RestImporterSpoonPlugin.java        # Entrada no menu Tools e fundo do canvas
│   └── RestImporterStepMenuExtension.java  # Menu de contexto no step Advanced REST Client
├── test/
│   └── RestImporterTest.java               # Testes de descoberta, parsing Postman/cURL e XML round-trip
├── build.ps1                               # Compilação, empacotamento JAR/ZIP e deploy local
├── install.ps1 / install.bat               # Instalador para usuários finais
└── LICENSE                                 # Licença MIT
```

## Licença

Distribuído sob a licença [MIT](LICENSE).
