package com.ems.attendance.service;

import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.entity.Attendance;
import org.springframework.stereotype.Component;

@Component
public class AttendanceMapper {

    public AttendanceResponse toResponse(Attendance a) {
        var e = a.getEmployee();
        Long departmentId = e != null && e.getDepartment() != null ? e.getDepartment().getId() : null;
        String departmentName = e != null && e.getDepartment() != null ? e.getDepartment().getName() : null;
        return new AttendanceResponse(
                a.getId(),
                e == null ? null : e.getId(),
                e == null ? null : e.getEmployeeCode(),
                e == null ? null : e.getFullName(),
                departmentId,
                departmentName,
                a.getAttendanceDate(),
                a.getCheckInAt(),
                a.getCheckOutAt(),
                a.getWorkingHours(),
                a.getStatus().name(),
                a.getRemarks(),
                a.getCreatedAt(),
                a.getUpdatedAt()
        );
    }
}
