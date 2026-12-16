# Testing Strategy

| Level | What it proves | Where |
|---|---|---|
| Unit tests (`*Test`) | a class, with the `[utest -> dsn~...]` evidence of a draft ADR | every module |
| Acceptance tests (`*CucumberTest`) | the scenarios of a use case, with `[at -> scn~...]` above the `@When` step | the module that implements the use case (ADR-13) |
| Processor tests | the annotation processor on in-memory sources, the way a client's build runs it | `ProcessorCompilation` |
| Integration tests (`*IT`) | the generated statements through a real SQL Gateway Composer, PostgreSQL, and Apache AGE | from `prove-the-generated-statements-through-a-real-gateway` |
| Trace | every requirement, scenario, constraint, and decision has its evidence | OpenFastTrace in the root `verify` (ADR-14) |

Scenarios tagged `@pending` are specified, traced, and not run. Every scenario of a use case shares one glue class per
module, so its `@When` step carries the `at` tags of every scenario it runs.
