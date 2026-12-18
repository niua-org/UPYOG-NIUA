# SonarQube and coverage notes

## Sonar export (`gis-service.json`, 10 issues)

All ten reported issues were addressed in unit tests (unused imports, AssertJ `containsEntry` / `isZero`, assertion chains, and single-invocation exception assertions). No rule suppressions were added in production code.

## JaCoCo

The `gis-service` module enforces **100% line and 100% branch** coverage on the full bundle (including `models/**` and `GisServiceApplication`) via `mvn verify`. No JaCoCo class excludes remain in the check configuration.