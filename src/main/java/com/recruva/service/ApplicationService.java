package com.recruva.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.recruva.db.entities.Application;
import com.recruva.db.entities.ApplicationStatusHistory;
import com.recruva.db.repositories.ApplicationRepository;
import com.recruva.db.repositories.ApplicationStatusHistoryRepository;
import com.recruva.db.repositories.JobRepository;
import com.recruva.db.repositories.OrganizationCandidateRepository;
import com.recruva.enums.ApplicationStatus;
import com.recruva.enums.JobStatus;
import com.recruva.enums.Permission;
import com.recruva.exception.ApplicationAlreadyExistsException;
import com.recruva.exception.ApplicationNotFoundException;
import com.recruva.exception.CandidateNotFoundException;
import com.recruva.exception.JobNotAcceptingApplicationsException;
import com.recruva.exception.JobNotFoundException;
import com.recruva.web.request.ApplicationRequest;
import com.recruva.web.request.ApplicationStatusUpdateRequest;
import com.recruva.web.response.AllowedApplicationStatusesResponse;
import com.recruva.web.response.ApplicationListItemResponse;
import com.recruva.web.response.ApplicationListResponse;
import com.recruva.web.response.ApplicationResponse;
import com.recruva.web.response.ApplicationStatusHistoryItemResponse;
import com.recruva.web.response.ApplicationStatusHistoryResponse;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class ApplicationService {

    private final SecurityService securityService;
    private final AuthorizationService authorizationService;
    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;
    private final OrganizationCandidateRepository organizationCandidateRepository;
    private final ApplicationStatusHistoryRepository applicationStatusHistoryRepository;

    public ApplicationResponse createApplication(UUID organizationId, ApplicationRequest request) {

        // Get membership of the current user in the organization
        var membership = securityService.getCurrentUserMembership(organizationId);

        // Check permissions for the current user to create an application in the
        // organization
        authorizationService.requirePermission(membership, Permission.MANAGE_APPLICATIONS);

        // Check if the job exists and belongs to the organization
        var job = jobRepository.findByIdAndOrganization(request.getJobId(), membership.getOrganization())
                .orElseThrow(() -> new JobNotFoundException("Job not found in the organization"));

        // Check if the job is published or not
        if (job.getStatus() != JobStatus.PUBLISHED) {
            throw new JobNotAcceptingApplicationsException("Applications can only be submitted for published jobs");
        }

        // Check if the candidate exists and belongs to the organization
        var organizationCandidate = organizationCandidateRepository
                .findByCandidate_IdAndOrganization_Id(request.getCandidateId(), organizationId)
                .orElseThrow(() -> new CandidateNotFoundException("Candidate does not belong to the organization"));

        // Already applied check
        boolean existingApplication = applicationRepository
                .existsByOrganizationCandidate_IdAndJob_Id(organizationCandidate.getId(), job.getId());

        if (existingApplication) {
            throw new ApplicationAlreadyExistsException("Candidate has already applied for this job");
        }

        // Create a new application entity and set its properties
        var application = new Application();

        application.setOrganizationCandidate(organizationCandidate);
        application.setJob(job);
        application.setStatus(ApplicationStatus.APPLIED);

        var now = LocalDateTime.now();
        application.setAppliedAt(now);
        application.setCreatedAt(now);
        application.setUpdatedAt(now);

        applicationRepository.save(application);

        var history = new ApplicationStatusHistory();

        history.setApplication(application);
        history.setOrganization(membership.getOrganization());
        history.setPreviousStatus(null);
        history.setNewStatus(ApplicationStatus.APPLIED);
        history.setChangedByUser(membership.getUser());
        history.setChangedAt(now);

        applicationStatusHistoryRepository.save(history);

        return ApplicationResponse.builder()
                .message("Application created successfully")
                .applicationId(application.getId())
                .success(true)
                .build();
    }

public ApplicationListResponse getApplicationsByJobOrganizationId(
        UUID organizationId,
        int page,
        int size,
        String search,
        ApplicationStatus status,
        UUID jobId) {

    var membership = securityService.getCurrentUserMembership(organizationId);

    authorizationService.requirePermission(
            membership, Permission.VIEW_APPLICATIONS);

    // Validate pagination
    if (page < 0) {
        throw new IllegalArgumentException("Page cannot be negative");
    }

    if (size < 1 || size > 100) {
        throw new IllegalArgumentException(
                "Page size must be between 1 and 100");
    }

    // Normalize search to avoid null parameter issues in PostgreSQL
    String normalizedSearch = search == null
            ? ""
            : search.trim();

    Pageable pageable = PageRequest.of(
            page,
            size,
            Sort.by(
                    Sort.Order.desc("appliedAt"),
                    Sort.Order.desc("id")
            )
    );

    Page<Application> applicationPage =
            applicationRepository.searchApplications(
                    organizationId,
                    normalizedSearch,
                    status,
                    jobId,
                    pageable
            );

    List<ApplicationListItemResponse> applicationResponses =
            applicationPage.getContent().stream()
                    .map(application -> {

                        var candidate = application
                                .getOrganizationCandidate()
                                .getCandidate();

                        var job = application.getJob();

                        return ApplicationListItemResponse.builder()
                                .applicationId(application.getId())
                                .candidateId(candidate.getId())
                                .candidateName(
                                        candidate.getFirstName() + " "
                                                + candidate.getLastName())
                                .candidateEmail(candidate.getEmail())
                                .jobId(job.getId())
                                .jobTitle(job.getTitle())
                                .status(application.getStatus())
                                .appliedAt(application.getAppliedAt())
                                .createdAt(application.getCreatedAt())
                                .updatedAt(application.getUpdatedAt())
                                .build();
                    })
                    .toList();

    return ApplicationListResponse.builder()
            .message("Applications retrieved successfully")
            .applications(applicationResponses)
            .success(true)
            .currentPage(applicationPage.getNumber())
            .pageSize(applicationPage.getSize())
            .totalElements(applicationPage.getTotalElements())
            .totalPages(applicationPage.getTotalPages())
            .hasNext(applicationPage.hasNext())
            .hasPrevious(applicationPage.hasPrevious())
            .build();
}

    public ApplicationListItemResponse getApplicationsByApplicationId(UUID organizationId, UUID applicationId) {
        // Get membership of the current user in the organization
        var membership = securityService.getCurrentUserMembership(organizationId);

        // Check permissions for the current user to view applications in the
        // organization
        authorizationService.requirePermission(membership, Permission.VIEW_APPLICATIONS);

        var application = applicationRepository.findByIdAndJob_OrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found in the organization"));

        var candidate = application.getOrganizationCandidate().getCandidate();

        var job = application.getJob();

        return ApplicationListItemResponse.builder()
                .applicationId(application.getId())
                .candidateId(candidate.getId())
                .candidateName(
                        candidate.getFirstName() + " " +
                                candidate.getLastName())
                .candidateEmail(candidate.getEmail())
                .jobId(job.getId())
                .jobTitle(job.getTitle())
                .status(application.getStatus())
                .appliedAt(application.getAppliedAt())
                .createdAt(application.getCreatedAt())
                .updatedAt(application.getUpdatedAt())
                .build();
    }

    public ApplicationResponse updateApplicationStatus(UUID organizationId, UUID applicationId,
            ApplicationStatusUpdateRequest request) {
        // Get membership of the current user in the organization
        var membership = securityService.getCurrentUserMembership(organizationId);

        var application = applicationRepository.findByIdAndJob_OrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found in the organization"));

        // Check if the user has permission to change the application status
        authorizationService.requireApplicationStatusPermission(membership, application, request.getStatus());


        // Set history for the application status change
        ApplicationStatus previousStatus = application.getStatus();
        ApplicationStatus newStatus = request.getStatus();

        var history = new ApplicationStatusHistory();

        history.setApplication(application);
        history.setOrganization(membership.getOrganization());
        history.setPreviousStatus(previousStatus);
        history.setNewStatus(newStatus);
        history.setChangedByUser(membership.getUser());
        history.setChangedAt(LocalDateTime.now());

        applicationStatusHistoryRepository.save(history);

        application.setStatus(request.getStatus());
        application.setUpdatedAt(LocalDateTime.now());

        applicationRepository.save(application);

        return ApplicationResponse.builder()
                .message("Application status updated successfully")
                .applicationId(application.getId())
                .success(true)
                .build();
    }

    public ApplicationStatusHistoryResponse getApplicationStatusHistory(UUID organizationId, UUID applicationId) {
        // Get membership of the current user in the organization
        var membership = securityService.getCurrentUserMembership(organizationId);

        // Check permissions for the current user to view applications in the
        // organization
        authorizationService.requirePermission(membership, Permission.VIEW_APPLICATIONS);

        var application = applicationRepository.findByIdAndJob_OrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found in the organization"));

        List<ApplicationStatusHistory> historyList = applicationStatusHistoryRepository
                .findByApplication_IdAndOrganization_IdOrderByChangedAtDesc(application.getId(), organizationId);

        List<ApplicationStatusHistoryItemResponse> historyResponses = historyList.stream()
                .map(history -> ApplicationStatusHistoryItemResponse.builder()
                        .id(history.getId())
                        .previousStatus(history.getPreviousStatus())
                        .newStatus(history.getNewStatus())
                        .changedByUserId(history.getChangedByUser().getId())
                        .changedAt(history.getChangedAt())
                        .build())
                .collect(Collectors.toList());

        return ApplicationStatusHistoryResponse.builder()
                .history(historyResponses)
                .message("Application status history retrieved successfully")
                .success(true)
                .build();
    }

    public AllowedApplicationStatusesResponse getAllowedApplicationStatuses(UUID organizationId, UUID applicationId){
        
        // Get membership of the current user in the organization
        var membership = securityService.getCurrentUserMembership(organizationId);

        var application = applicationRepository.findByIdAndJob_OrganizationId(applicationId, organizationId)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found in the organization"));

        var allowedStatuses = authorizationService.getAllowedApplicationStatuses(membership, application);

        return AllowedApplicationStatusesResponse.builder()
                .allowedStatuses(allowedStatuses)
                .success(true)
                .build();
    }
}
