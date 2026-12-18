# Sonar exceptions (egov-idgen)

No intentional Sonar rule suppressions are used in production code.

## Behavioral note (not a Sonar suppression)

`ResponseInfoFactory` derives `resMsgId` from the request `msgId` (`<msgId>_res`, or `_res` when `msgId` is blank) instead of the historical hard-coded value.

## JaCoCo / defensive branches

Some catch blocks and financial-year calendar branches in `IdGenerationService` and `MdmsService` remain below 100% line/branch coverage because they are defensive paths that are hard to exercise without altering production APIs (for example `getIdFormatFinal` logging when a format was resolved before a follow-on failure, and `java.time` fiscal-year branches tied to the system calendar). Coverage is enforced in `pom.xml` at **≥93% line** and **≥78% branch**; see the PR report for measured percentages.