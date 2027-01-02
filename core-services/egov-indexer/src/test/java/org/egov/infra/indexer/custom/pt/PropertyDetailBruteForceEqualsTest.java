package org.egov.infra.indexer.custom.pt;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class PropertyDetailBruteForceEqualsTest {

    @Test
    void equals_exercisesNullableFieldBranches() {
        OwnerInfo owner = new OwnerInfo();
        owner.setUuid("o");
        owner.setName("n");
        owner.setMobileNumber("1");
        Set<OwnerInfo> owners = new HashSet<>(Set.of(owner));

        List<Long> floors = Arrays.asList(null, 1L);
        List<Float> areas = Arrays.asList(null, 1.5f);
        List<String> tenants = Arrays.asList(null, "tenant");
        List<String> years = Arrays.asList(null, "2024-25");
        List<PropertyDetail.SourceEnum> sources = Arrays.asList(null, PropertyDetail.SourceEnum.MUNICIPAL_RECORDS);
        List<PropertyDetail.ChannelEnum> channels = Arrays.asList(null, PropertyDetail.ChannelEnum.CITIZEN);
        List<Set<OwnerInfo>> ownerSets = Arrays.asList(null, owners);
        List<String> usages = Arrays.asList(null, "residential");
        List<Long> assessmentDates = Arrays.asList(null, 99L);
        Institution sharedInstitution = new Institution();
        List<Institution> institutions = Arrays.asList(null, sharedInstitution);
        List<OwnerInfo> citizens = Arrays.asList(null, owner);

        for (Long fL : floors) {
            for (Float laL : areas) {
                for (Float baL : areas) {
                    for (Long aL : assessmentDates) {
                        for (Institution iL : institutions) {
                            for (String tL : tenants) {
                                for (OwnerInfo cL : citizens) {
                                    for (String yL : years) {
                                        for (PropertyDetail.SourceEnum sL : sources) {
                                            for (String uL : usages) {
                                                for (PropertyDetail.ChannelEnum chL : channels) {
                                                    for (Set<OwnerInfo> oL : ownerSets) {
                                                        PropertyDetail left = base(fL, laL, baL, aL, iL, tL, cL, yL, sL, uL, chL, oL);
                                                        for (Long fR : floors) {
                                                            for (Float laR : areas) {
                                                                for (Float baR : areas) {
                                                                    for (Long aR : assessmentDates) {
                                                                        for (Institution iR : institutions) {
                                                                            for (String tR : tenants) {
                                                                                for (OwnerInfo cR : citizens) {
                                                                                    for (String yR : years) {
                                                                                        for (PropertyDetail.SourceEnum sR : sources) {
                                                                                            for (String uR : usages) {
                                                                                                for (PropertyDetail.ChannelEnum chR : channels) {
                                                                                                    for (Set<OwnerInfo> oR : ownerSets) {
                                                                                                        PropertyDetail right = base(fR, laR, baR, aR, iR, tR, cR, yR, sR, uR, chR, oR);
                                                                                                        left.equals(right);
                                                                                                        right.equals(left);
                                                                                                    }
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        PropertyDetail sample = base(1L, 1.5f, 2.5f, 99L, new Institution(), "tenant", owner, "2024-25",
                PropertyDetail.SourceEnum.FIELD_SURVEY, "residential", PropertyDetail.ChannelEnum.SYSTEM, owners);
        sample.equals(sample);
        sample.equals(null);
        sample.equals("other");

        PropertyDetail blank = new PropertyDetail();
        blank.equals(new PropertyDetail());

        PropertyDetail minimal = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        assertThat(minimal).isEqualTo(PropertyDetail.builder().tenantId("t").financialYear("fy").build());
        assertThat(sample).isEqualTo(sample).isNotEqualTo("other");
    }

    private static PropertyDetail base(Long floors, Float land, Float buildUp, Long assessmentDate,
                                       Institution institution, String tenant, OwnerInfo citizen, String year,
                                       PropertyDetail.SourceEnum source, String usage, PropertyDetail.ChannelEnum channel,
                                       Set<OwnerInfo> owners) {
        return PropertyDetail.builder()
                .noOfFloors(floors)
                .landArea(land)
                .buildUpArea(buildUp)
                .assessmentDate(assessmentDate)
                .institution(institution)
                .tenantId(tenant)
                .citizenInfo(citizen)
                .financialYear(year)
                .source(source)
                .usage(usage)
                .channel(channel)
                .owners(owners)
                .units(List.of())
                .build();
    }
}