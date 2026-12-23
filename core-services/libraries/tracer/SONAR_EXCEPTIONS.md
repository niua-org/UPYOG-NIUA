# Sonar / JaCoCo coverage exceptions (tracer library)

## JaCoCo gates (current)

Verified with `cd core-services/libraries/tracer && mvn clean verify`:

| Metric | Achieved | `pom.xml` minimum |
|--------|----------|-------------------|
| Line   | **100%** (744/744) | `1.00` |
| Branch | **100%** (364/364) | `1.00` |

## Test-only helpers

| Artifact | Purpose |
|----------|---------|
| `TestApiDetailsChild`, `TestErrorEntityChild`, `TestErrorDetailChild`, `TestTracerPropertiesChild` | Subtypes overriding Lombok `canEqual` to exercise rejection branches in JaCoCo without changing production classes. |

## Offline smoke

`TracerLibraryOfflineSmokeTest` (`@Tag("smoke")`) boots `TracerConfiguration` with a mocked `KafkaTemplate` and runs `TracerFilter` against a JSON POST. No live UPYOG stack is required.

## Unresolved Sonar items

None from the original 85-issue export remain open in code; any future Sonar run should be clean aside from known external CI (`coderabbitai/ai-pr-reviewer`).