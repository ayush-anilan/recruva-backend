package com.recruva.web.response;

import java.util.List;

import com.recruva.enums.ApplicationStatus;

import lombok.Builder;
import lombok.Data;


@Data
@Builder
public class AllowedApplicationStatusesResponse {
    
    private List<ApplicationStatus> allowedStatuses;
    private boolean success;
}
