
package com.recruva.db.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recruva.db.entities.Application;
import com.recruva.enums.ApplicationStatus;

public interface ApplicationRepository extends JpaRepository<Application, UUID> {

    boolean existsByOrganizationCandidate_IdAndJob_Id(
            UUID organizationCandidateId,
            UUID jobId
    );

    Optional<Application> findByIdAndJob_OrganizationId(
            UUID applicationId,
            UUID organizationId
    );

    @Query(
        value = """
            SELECT a
            FROM Application a
            JOIN FETCH a.organizationCandidate oc
            JOIN FETCH oc.candidate c
            JOIN FETCH a.job j
            WHERE j.organization.id = :organizationId
            AND (:status IS NULL OR a.status = :status)
            AND (:jobId IS NULL OR j.id = :jobId)
            AND (
                :search = ''
                OR LOWER(c.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(c.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(CONCAT(c.firstName, ' ', c.lastName))
                    LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(c.email) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(j.title) LIKE LOWER(CONCAT('%', :search, '%'))
            )
            """,
        countQuery = """
            SELECT COUNT(a)
            FROM Application a
            JOIN a.organizationCandidate oc
            JOIN oc.candidate c
            JOIN a.job j
            WHERE j.organization.id = :organizationId
            AND (:status IS NULL OR a.status = :status)
            AND (:jobId IS NULL OR j.id = :jobId)
            AND (
                :search = ''
                OR LOWER(c.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(c.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(CONCAT(c.firstName, ' ', c.lastName))
                    LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(c.email) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(j.title) LIKE LOWER(CONCAT('%', :search, '%'))
            )
            """
    )
    Page<Application> searchApplications(
            @Param("organizationId") UUID organizationId,
            @Param("search") String search,
            @Param("status") ApplicationStatus status,
            @Param("jobId") UUID jobId,
            Pageable pageable
    );
}
