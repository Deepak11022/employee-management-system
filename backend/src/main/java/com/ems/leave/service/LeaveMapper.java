package com.ems.leave.service;

import com.ems.leave.dto.LeaveRequestResponse;
import com.ems.leave.dto.LeaveTypeDto;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveType;
import org.springframework.stereotype.Component;

@Component
public class LeaveMapper {

    public LeaveRequestResponse toResponse(LeaveRequest l) {
        var e = l.getEmployee();
        String departmentName = e != null && e.getDepartment() != null ? e.getDepartment().getName() : null;
        return new LeaveRequestResponse(
                l.getId(),
                e == null ? null : e.getId(),
                e == null ? null : e.getFullName(),
                e == null ? null : e.getEmployeeCode(),
                departmentName,
                l.getLeaveType() == null ? null : l.getLeaveType().getId(),
                l.getLeaveType() == null ? null : l.getLeaveType().getName(),
                l.getStartDate(),
                l.getEndDate(),
                l.getNumberOfDays(),
                l.getReason(),
                l.getStatus().name(),
                l.getApprovedBy(),
                l.getApprovalRemarks(),
                l.getApprovedAt(),
                l.getCreatedAt(),
                l.getUpdatedAt()
        );
    }

    public LeaveTypeDto toTypeDto(LeaveType t) {
        return new LeaveTypeDto(t.getId(), t.getName(), t.getDescription(), t.getAnnualQuota(),
                t.isPaid(), t.isActive(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
