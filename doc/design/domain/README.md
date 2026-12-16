# Domain Model and Specifications

The product's own domain is the semantic graph composer itself. It has six bounded contexts, each a feature of
[System Requirements](../../system_requirements.md) (ADR-12):

| Context | Feature | Module |
|---|---|---|
| [Semantic Model](semantic-model/feature.md) | `feat~semantic-model~1` | `semantic-graph-model`, `semantic-graph-processor` |
| [Translation](translation/feature.md) | `feat~translation~1` | `semantic-graph-translator` |
| [Persistence](persistence/feature.md) | `feat~persistence~1` | `semantic-graph-hibernate`, `semantic-graph-spring` |
| [Analytics](analytics/feature.md) | `feat~analytics~1` | planned (OS-3) |
| [Specification](specification/feature.md) | `feat~specification~1` | planned (build checks) |
| [Workspaces](workspaces/feature.md) | `feat~workspaces~1` | planned (OS-2 and OS-5, the workspace studio) |

## Context map

```text
Specification ──derives──▶ Semantic Model ──is translated by──▶ Translation ──is run by──▶ Persistence
                                 │                                                         │
                                 └──────────── events and history ──▶ Analytics ◀──────────┘
                                                                         │
                                         SQL Gateway Composer (upstream, conformist: its markers and log)
```

Every term is defined in the [glossary](glossary.md).
