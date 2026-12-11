
package com.recruva.db.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recruva.db.entities.OrganizationCandidate;

public interface OrganizationCandidateRepository
        extends JpaRepository<OrganizationCandidate, UUID> {

    Optional<OrganizationCandidate> findByCandidate_IdAndOrganization_Id(
            UUID candidateId,
            UUID organizationId
    );


@Query(
    value = """
        SELECT oc
        FROM OrganizationCandidate oc
        JOIN FETCH oc.candidate c
        WHERE oc.organization.id = :organizationId
        AND (
            :search = ''
            OR LOWER(c.firstName) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(c.lastName) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(c.email) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(CONCAT(c.firstName, ' ', c.lastName))
                LIKE CONCAT('%', LOWER(:search), '%')
        )
        ORDER BY c.createdAt DESC, c.id DESC
        """,
    countQuery = """
        SELECT COUNT(oc)
        FROM OrganizationCandidate oc
        JOIN oc.candidate c
        WHERE oc.organization.id = :organizationId
        AND (
            :search = ''
            OR LOWER(c.firstName) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(c.lastName) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(c.email) LIKE CONCAT('%', LOWER(:search), '%')
            OR LOWER(CONCAT(c.firstName, ' ', c.lastName))
                LIKE CONCAT('%', LOWER(:search), '%')
        )
        """
)
Page<OrganizationCandidate> searchByOrganizationId(
        @Param("organizationId") UUID organizationId,
        @Param("search") String search,
        Pageable pageable
);
}
