# AgentesIA

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Maven](https://img.shields.io/badge/Maven-3.9+-C71A36)
![Ollama](https://img.shields.io/badge/LLM-Ollama%20local-black)
![JUnit 5](https://img.shields.io/badge/Tests-JUnit%205-25A162)

Aplicación de escritorio y consola en **Java 21** para ejecutar agentes de IA locales contra [Ollama](https://ollama.com/), sin depender de APIs externas ni enviar datos fuera del equipo.

> Desarrollado a partir del **Taller de Agentes de IA** dictado por **Emilio Mayer** en la **Universidad Provincial de Córdoba (UPC)**, como evolución del [proyecto base del taller](https://github.com/EmilioM1983/taller-aplicaciones-con-ia).

## Características principales

- **Streaming en tiempo real** tanto en la interfaz gráfica (Swing + FlatLaf) como en modo `--console`.
- **Cancelación real** de generaciones en curso, cerrando el stream HTTP y restaurando la UI sin fragmentos tardíos.
- **Selector dinámico de modelos** en la ventana consultando `GET /api/tags` de Ollama en segundo plano (con fallback al modelo configurado).
- **Prompts de sistema separados y temperatura por agente**: las instrucciones viajan en el campo `system` de Ollama con temperatura dedicada (`0.2` código, `0.3` traducción).
- **Copiar y exportar resultados**: copia directa al portapapeles o exportación en `UTF-8` con nombre sugerido por timestamp en `exports/`.
- **Resiliencia y validación fail-fast**: validación de `application.properties` al arrancar, timeouts explícitos, detección de streams truncados (`done: true`) y reintentos acotados ante fallas transitorias de red.

---

## Inicio rápido

### Requisitos

- **JDK 21**
- **Maven 3.9+** (o el embebido de IntelliJ IDEA)
- **Ollama** instalado y en ejecución
- Al menos un modelo descargado, por defecto:

```bash
ollama pull llama3.2:3b
```

### Instalación y ejecución

1. Clonar el repositorio:

   ```bash
   git clone https://github.com/ChiaraMadera/agentes-ia.git
   cd agentes-ia
   ```

2. Ejecutar en modo **interfaz gráfica** (por defecto):

   ```bash
   mvn compile exec:java -Dexec.mainClass="org.example.Main"
   ```

3. O ejecutar en modo **consola interactiva**:

   ```bash
   mvn compile exec:java -Dexec.mainClass="org.example.Main" -Dexec.args="--console"
   ```

### Verificación rápida

Al abrir la ventana (*Agentes IA - Agentes Inteligentes*), seleccione un agente y un modelo, ingrese una consulta y presione **Ejecutar** (o `Ctrl+Enter`). El resultado aparecerá en vivo en el panel inferior; se puede detener con **Cancelar**, copiar con **Copiar** o guardar con **Exportar**.

---

## Agentes disponibles

| ID | Agente | Temperatura | Entrada | Salida |
|---|---|---:|---|---|
| `code-generator` | Generador de código | `0.2` | Especificación en lenguaje natural | Código sin explicaciones adicionales |
| `text-translator` | Traductor de textos al español | `0.3` | Texto en cualquier idioma | Traducción al castellano |

### Cómo agregar un agente nuevo

Los agentes se registran de forma declarativa en `AgentRegistry.defaultRegistry()` mediante `AgentDefinition.fromSystemPrompt(...)`, sin crear nuevas clases de agente ni tocar la UI ni la consola:

```java
AgentDefinition.fromSystemPrompt(
        "summarizer",
        "Resumidor de textos",
        "Ingrese el texto a resumir:",
        "Resume el siguiente texto en tres puntos clave en español.",
        0.3
)
```

---

## Configuración

El archivo [src/main/resources/application.properties](src/main/resources/application.properties) define los parámetros de conexión y se valida al iniciar (en `UTF-8`):

| Propiedad | Valor por defecto | Descripción |
|---|---|---|
| `ollama.url` | `http://localhost:11434/api/generate` | Endpoint de generación de Ollama (`http`/`https` con host) |
| `ollama.model` | `llama3.2:3b` | Modelo por defecto al iniciar la aplicación |
| `ollama.timeout.seconds` | `120` | Tiempo máximo de espera por respuesta (entero positivo) |

Los logs se configuran en [src/main/resources/logback.xml](src/main/resources/logback.xml) hacia `System.err` (`root=WARN`, `org.example=INFO`) para mantener limpia la salida estándar en modo `--console`.

---

## Arquitectura

```text
Main (raíz de composición)
 ├── Config.load() ◄── application.properties (UTF-8)
 ├── OllamaClient (LlmClient, AutoCloseable)
 ├── AgentRegistry (AgentDefinition...)
 ├── ResultExporter (UTF-8, Clock inyectable)
 │
 ├──► AgentUI (Swing + FlatLaf + SwingWorker)
 └──► Console (--console, streaming en stdout)
        │
        ▼
  AgentDefinition.create(LlmClient)
        │
        ▼
   PromptAgent (IAgent) ──► LlmRequest (prompt, system, model, temperature)
        │
        ▼
   OllamaClient ──HTTP POST /api/generate (NDJSON stream)──► Ollama
                ──HTTP GET  /api/tags (modelos locales) ──► Ollama
```

| Capa | Clases | Responsabilidad |
|---|---|---|
| Composición | `Main` | Carga configuración, arma dependencias e inicializa GUI (en EDT) o consola |
| Interfaz | `AgentUI`, `Console` | Selección de agente/modelo, streaming, cancelación, copiado y exportación |
| Registro | `AgentRegistry`, `AgentDefinition` | Registro inmutable y extensible de agentes desacoplado de Swing |
| Agentes | `IAgent`, `PromptAgent` | Validación de entrada y ejecución bloqueante o en streaming |
| Prompts | `PromptTemplate`, `GeneratorCodePrompt`, `TranslatorTextPrompt` | Instrucciones de sistema aisladas del flujo de ejecución |
| Cliente LLM | `LlmClient`, `LlmRequest`, `OllamaClient`, `LlmClientException` | Puerto y adaptador HTTP (streaming NDJSON, `/api/tags`, timeouts y reintentos) |
| Exportación | `ResultExporter` | Sugerencia de nombre por timestamp y escritura en disco en `UTF-8` |
| Configuración | `Config`, `ConfigException` | Carga y validación fail-fast de `application.properties` |
| DTOs | `RequestDTO`, `ResponseDTO`, `TagsResponseDTO` | Contratos JSON de Ollama con `record` de Java 21 |

---

## Tests

Ejecutar la suite automatizada (sin requerir Ollama corriendo):

```bash
mvn test
```

| Suite | Qué verifica |
|---|---|
| `OllamaClientTest` | Respuestas 2xx/4xx, JSON inválido, streaming NDJSON, detección de corte sin `done`, interrupción limpia, no-reintento en timeout, recuperación en falla transitoria de IO, serialización de `system`/`model`/`temperature` y `/api/tags` |
| `AgentTest` | `PromptAgent` (bloqueante y streaming), separación de `systemPrompt`/modelo/temperatura y validación de entradas |
| `AgentRegistryTest` | Registro por defecto, extensibilidad con agentes personalizados y rechazo de IDs duplicados o inválidos |
| `ConfigTest` | Carga desde classpath y stream, UTF-8, valores por defecto y validación de URLs/timeouts inválidos |
| `ResultExporterTest` | Generación determinística de nombres con `Clock`, creación de directorios y escritura en `UTF-8` |
| `ConsoleTest` | Flujo de menú, manejo de errores, registro inyectado y salida por streaming |

---

## Estructura del proyecto

```text
src/
├── main/
│   ├── java/org/example/
│   │   ├── Main.java
│   │   ├── agents/       # IAgent, PromptAgent, AgentDefinition, AgentRegistry
│   │   ├── client/       # LlmClient, LlmRequest, OllamaClient, LlmClientException
│   │   ├── config/       # Config, ConfigException
│   │   ├── dtos/         # RequestDTO, ResponseDTO, TagsResponseDTO
│   │   ├── export/       # ResultExporter
│   │   ├── prompts/      # PromptTemplate y prompts por dominio
│   │   └── ui/           # AgentUI (Swing) y Console (--console)
│   └── resources/
│       ├── application.properties
│       └── logback.xml
└── test/java/org/example/
    ├── agents/           # AgentTest, AgentRegistryTest
    ├── client/           # OllamaClientTest
    ├── config/           # ConfigTest
    ├── export/           # ResultExporterTest
    └── ui/               # ConsoleTest
```

---

## Próximos pasos

- Soporte de historial conversacional multi-turno migrando a `/api/chat`.
- Resaltado de sintaxis / renderizado Markdown en el panel de resultado de Swing.
- Empaquetado ejecutable independiente (`maven-shade-plugin` o `jpackage`).

## Autoría

**Chiara Madera** — proyecto evolutivo del Taller de Agentes de IA (UPC).
