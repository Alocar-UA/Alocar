# Documentation

## Our reports

| Document | Files | Status |
| -------- | ----- | ------ |
| Product Specification (corrected product concept) | [PDF](reports/Alocar-Product-Specs.pdf) · [DOCX](reports/Alocar-Product-Specs.docx) | All sections written and checked against the code; the values marked «proposta» were decided by the PO on 13/12/2026 |
| QA Manual | [PDF](reports/Alocar-QA-Manual.pdf) · [DOCX](reports/Alocar-QA-Manual.docx) | Final version (I5): practices compliance table with the evidence of each practice, roles, AI declaration and analysis; Jira reports in `reports/jira-*.png` |
| Final presentation | [PDF](reports/Alocar-Presentation.pdf) | Slides of the final presentation (22/12/2026), exported from Canva |
| QA Manual v1 | [PDF](reports/Alocar-QA-Manual-v1.pdf) · [DOCX](reports/Alocar-QA-Manual-v1.docx) | v1 (I3), kept as history: stack, tools and SLOs then marked «proposta» |

## Deployment

- [Continuous deployment to the group VM](deployment.md)

## Quality

- [Load tests (k6) against the SLOs](load-tests.md)
- [PO decisions on the rules marked «proposta»](po-decisions.md) (questions and the answers of 13/12/2026; question 9, on returning only by the lock, is still open)

## Diagrams

| Diagram | File |
| ------- | ---- |
| Jira timeline: sprints and epics (Product Specs, figure 1; screenshot) | [jira-timeline.png](reports/jira-timeline.png) |
| Domain class diagram (Product Specs, figure 3) | [class-diagram.png](diagrams/class-diagram.png) · [source](diagrams/class-diagram.puml) |
| Scooter state diagram (figure 4) | [scooter-state-diagram.png](diagrams/scooter-state-diagram.png) · [source](diagrams/scooter-state-diagram.puml) |
| Logical architecture (Product Specs, figure 5) | [architecture.png](diagrams/architecture.png) · [source](diagrams/architecture.puml) |
| Sequence of a use: pick up, telemetry, return (figure 6) | [use-sequence.png](diagrams/use-sequence.png) · [source](diagrams/use-sequence.puml) |
| Deployment on the VM (figure 7) | [deployment.png](diagrams/deployment.png) · [source](diagrams/deployment.puml) |

The `.puml` files are the sources of the PNGs; after changing one, render it with
[PlantUML](https://plantuml.com/) (`java -jar plantuml.jar -tpng -charset UTF-8 docs/diagrams/<name>.puml`).

![Domain class diagram](diagrams/class-diagram.png)

![Scooter state diagram](diagrams/scooter-state-diagram.png)

## AI

- [Critical analysis of AI's contribution, with data](ai-analysis.md) (AI5; summarised in the QA Manual, section 6.6)

## Course material

- [Group project assignment guidelines](TQS26-%20Group%20project%20assignment%20guidelines.docx)
- [Service pools concretization](Service_Pools_Concretization.pdf)
- [Product Specs report template](TQS26-%20Product%20Specs%20report%20%28template%29.docx)
- [Quality Manual report template](TQS26-%20Quality%20Manual%20report%20%28template%29.docx)
- [Jira and Xray setup for basic usage](TQS26%20-%20Jira%20and%20Xray%20setup%20for%20basic%20usage.pptx)
