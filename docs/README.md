# Documentation

## Our reports

| Document | Files | Status |
| -------- | ----- | ------ |
| Product Specification (corrected product concept) | [PDF](reports/Alocar-Product-Specs.pdf) · [DOCX](reports/Alocar-Product-Specs.docx) | Draft: sections 4 (architecture) and 5 (API) written; rules marked «proposta» waiting for the PO's answers; sections 1.2, 1.3 and 2.3 still to complete |
| QA Manual v1 | [PDF](reports/Alocar-QA-Manual-v1.pdf) · [DOCX](reports/Alocar-QA-Manual-v1.docx) | v1: stack, tools and SLOs marked «proposta» pending group confirmation |

## Deployment

- [Continuous deployment to the group VM](deployment.md)

## Quality

- [Load tests (k6) against the SLOs](load-tests.md)
- [PO decisions on the rules marked «proposta»](po-decisions.md) (questions; answers pending)

## Diagrams

| Diagram | File |
| ------- | ---- |
| Domain class diagram (Product Specs, figure 2) | [class-diagram.png](diagrams/class-diagram.png) · [source](diagrams/class-diagram.puml) |
| Scooter state diagram (figure 3) | [scooter-state-diagram.png](diagrams/scooter-state-diagram.png) · [source](diagrams/scooter-state-diagram.puml) |
| Logical architecture (Product Specs, figure 4) | [architecture.png](diagrams/architecture.png) · [source](diagrams/architecture.puml) |
| Sequence of a use: pick up, telemetry, return (figure 5) | [use-sequence.png](diagrams/use-sequence.png) · [source](diagrams/use-sequence.puml) |
| Deployment on the VM (figure 6) | [deployment.png](diagrams/deployment.png) · [source](diagrams/deployment.puml) |

The `.puml` files are the sources of the PNGs; after changing one, render it with
[PlantUML](https://plantuml.com/) (`java -jar plantuml.jar -tpng -charset UTF-8 docs/diagrams/<name>.puml`).

![Domain class diagram](diagrams/class-diagram.png)

![Scooter state diagram](diagrams/scooter-state-diagram.png)

## Course material

- [Group project assignment guidelines](TQS26-%20Group%20project%20assignment%20guidelines.docx)
- [Service pools concretization](Service_Pools_Concretization.pdf)
- [Product Specs report template](TQS26-%20Product%20Specs%20report%20%28template%29.docx)
- [Quality Manual report template](TQS26-%20Quality%20Manual%20report%20%28template%29.docx)
- [Jira and Xray setup for basic usage](TQS26%20-%20Jira%20and%20Xray%20setup%20for%20basic%20usage.pptx)
