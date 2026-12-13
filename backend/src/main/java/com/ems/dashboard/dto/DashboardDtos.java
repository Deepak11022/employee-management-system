package com.ems.dashboard.dto;

import java.time.Instant;
import java.util.List;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record TodayAttendanceDto(
            long totalRecords,
            long present,
            long absent,
            long halfDay,
            long leave,
            long checkedIn,
            long checkedOut,
            long totalActiveEmployees,
            double attendanceRatePercent
    ) {
    }

    public record AttendanceTrendPointDto(
            String date, long present, long absent, long halfDay, long leave, long total
    ) {
    }

    public record ActivityDto(
            Long id, Long actorUserId, String action, String entityType, Long entityId,
            String details, Instant timestamp
    ) {
    }

    public record EmployeeStatsDto(
            long totalEmployees, long activeEmployees, long inactiveEmployees, long onLeave,
            long probation, long totalDepartments
    ) {
    }

    public record AdminDashboardDto(
            long totalEmployees,
            long activeEmployees,
            long inactiveEmployees,
            long totalDepartments,
            TodayAttendanceDto todaysAttendance,
            long employeesOnLeave,
            List<com.ems.department.dto.DepartmentStatsDto> departmentWiseEmployeeStats,
            List<AttendanceTrendPointDto> attendanceChart,
            List<ActivityDto> recentEmployeeActivities
    ) {
    }

    public record HrDashboardDto(
            EmployeeStatsDto employeeStatistics,
            long pendingLeaveRequests,
            List<com.ems.leave.dto.LeaveRequestResponse> pendingLeave,
            TodayAttendanceDto attendanceOverview,
            List<com.ems.department.dto.DepartmentStatsDto> departmentStatistics,
            List<ActivityDto> recentActivities
    ) {
    }

    public record LeaveStatusSummaryDto(long pending, long approved, long rejected, long cancelled, long total) {
    }

    public record EmployeeDashboardDto(
            com.ems.employee.dto.EmployeeResponse profile,
            com.ems.attendance.dto.AttendanceResponse todaysAttendance,
            boolean checkedIn,
            boolean checkedOut,
            com.ems.attendance.dto.MonthlyAttendanceSummaryDto monthlyAttendance,
            List<com.ems.leave.dto.LeaveBalanceDto> leaveBalance,
            LeaveStatusSummaryDto leaveRequestStatus,
            List<com.ems.notification.dto.NotificationDto> recentNotifications
    ) {
    }
}
