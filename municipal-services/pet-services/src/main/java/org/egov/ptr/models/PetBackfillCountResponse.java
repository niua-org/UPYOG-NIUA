package org.egov.ptr.models;

/**
 * Count of registrations still requiring identity or address backfill.
 *
 * @param remainingCount registrations with missing references
 */
public record PetBackfillCountResponse(int remainingCount) {
}
