package org.egov.infra.indexer.models;

import org.egov.infra.indexer.models.AuditDetails;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IndexJobModelTest {

    @Test
    void statusEnum_roundTripsKnownValues() {
        assertThat(IndexJob.StatusEnum.fromValue("INPROGRESS")).isEqualTo(IndexJob.StatusEnum.INPROGRESS);
        assertThat(IndexJob.StatusEnum.fromValue("completed")).isEqualTo(IndexJob.StatusEnum.COMPLETED);
        assertThat(IndexJob.StatusEnum.fromValue("FAILED")).isEqualTo(IndexJob.StatusEnum.FAILED);
        assertThat(IndexJob.StatusEnum.fromValue("unknown")).isNull();
    }

    @Test
    void statusEnum_toString_returnsValue() {
        assertThat(IndexJob.StatusEnum.INPROGRESS).hasToString("INPROGRESS");
    }

    @Test
    void builder_populatesFields() {
        IndexJob job = IndexJob.builder()
                .jobId("job-1")
                .jobStatus(IndexJob.StatusEnum.INPROGRESS)
                .recordsToBeIndexed(10)
                .totalRecordsIndexed(5)
                .build();

        assertThat(job.getJobId()).isEqualTo("job-1");
        assertThat(job.getJobStatus()).isEqualTo(IndexJob.StatusEnum.INPROGRESS);
        assertThat(job.getRecordsToBeIndexed()).isEqualTo(10);
        assertThat(job.getTotalRecordsIndexed()).isEqualTo(5);
    }

    @Test
    void equalsAndHashCode_considersCoreFields() {
        IndexJob left = IndexJob.builder().jobId("j").tenantId("t1").jobStatus(IndexJob.StatusEnum.FAILED).build();
        IndexJob same = IndexJob.builder().jobId("j").tenantId("t1").jobStatus(IndexJob.StatusEnum.FAILED).build();
        IndexJob other = IndexJob.builder().jobId("j2").tenantId("t1").build();

        assertThat(left)
                .isEqualTo(same)
                .hasSameHashCodeAs(same)
                .isNotEqualTo(other)
                .isNotEqualTo(null)
                .isNotEqualTo("string");
    }

    @Test
    void equals_sameReference_returnsTrue() {
        IndexJob job = IndexJob.builder().jobId("x").build();
        assertThat(job.equals(job)).isTrue();
    }

    @Test
    void lombokData_settersAndGetters() {
        IndexJob job = new IndexJob();
        job.setJobId("id");
        job.setTenantId("t1");
        assertThat(job.getJobId()).isEqualTo("id");
        assertThat(job.getTenantId()).isEqualTo("t1");
    }

    @Test
    void equals_detectsDifferencesOnEveryField() {
        IndexJob base = fullJob();
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setJobId("other")));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setRequesterId("other")));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setTypeOfJob(org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum.REINDEX)));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setOldIndex("old2")));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setNewIndex("new2")));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setJobStatus(IndexJob.StatusEnum.COMPLETED)));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setTotalTimeTakenInMS(99L)));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setRecordsToBeIndexed(99)));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setTotalRecordsIndexed(99)));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setTenantId("other")));
        assertThat(base).isNotEqualTo(fullJobMutated(base, b -> b.setAuditDetails(AuditDetails.builder().createdBy("x").build())));
    }

    private static IndexJob fullJob() {
        return IndexJob.builder()
                .jobId("j")
                .requesterId("r")
                .typeOfJob(org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum.INDEX)
                .oldIndex("old")
                .newIndex("new")
                .jobStatus(IndexJob.StatusEnum.INPROGRESS)
                .totalTimeTakenInMS(1L)
                .recordsToBeIndexed(1)
                .totalRecordsIndexed(1)
                .tenantId("t")
                .auditDetails(AuditDetails.builder().createdBy("a").build())
                .build();
    }

    private static IndexJob fullJobMutated(IndexJob copyFrom, java.util.function.Consumer<IndexJob> mutator) {
        IndexJob job = IndexJob.builder()
                .jobId(copyFrom.getJobId())
                .requesterId(copyFrom.getRequesterId())
                .typeOfJob(copyFrom.getTypeOfJob())
                .oldIndex(copyFrom.getOldIndex())
                .newIndex(copyFrom.getNewIndex())
                .jobStatus(copyFrom.getJobStatus())
                .totalTimeTakenInMS(copyFrom.getTotalTimeTakenInMS())
                .recordsToBeIndexed(copyFrom.getRecordsToBeIndexed())
                .totalRecordsIndexed(copyFrom.getTotalRecordsIndexed())
                .tenantId(copyFrom.getTenantId())
                .auditDetails(copyFrom.getAuditDetails())
                .build();
        mutator.accept(job);
        return job;
    }
}
