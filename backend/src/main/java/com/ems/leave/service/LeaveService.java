package com.ems.leave.service;

import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.common.response.PageResponse;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.leave.dto.LeaveBalanceDto;
import com.ems.leave.dto.LeaveRequestCreate;
import com.ems.leave.dto.LeaveRequestResponse;
import com.ems.leave.dto.LeaveTypeDto;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import com.ems.leave.entity.LeaveType;
import com.ems.leave.repository.LeaveRequestRepository;
import com.ems.leave.repository.LeaveTypeRepository;
import com.ems.notification.entity.NotificationType;
import com.ems.notification.service.NotificationService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class LeaveService {

    private static final List<LeaveStatus> BLOCKING_OVERLAP_STATUSES = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final LeaveMapper mapper;

    public LeaveService(LeaveRequestRepository leaveRequestRepository,
                        LeaveTypeRepository leaveTypeRepository,
                        EmployeeRepository employeeRepository,
                        AttendanceRepository attendanceRepository,
                        NotificationService notificationService,
                        AuditService auditService,
                        LeaveMapper mapper) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveTypeRepository = leaveTypeRepository;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.mapper = mapper;
    }

    // ---------- queries ----------

    public List<LeaveTypeDto> leaveTypes() {
        return leaveTypeRepository.findByActiveTrueOrderByNameAsc().stream().map(mapper::toTypeDto).toList();
    }

    public List<LeaveRequestResponse> myLeaves(Long employeeId) {
        return leaveRequestRepository.findByEmployee_IdOrderByCreatedAtDesc(employeeId).stream()
                .map(mapper::toResponse).toList();
    }

    public PageResponse<LeaveRequestResponse> search(Long employeeId, Long leaveTypeId, String status,
                                                     Long departmentId, LocalDate from, LocalDate to,
                                                     Pageable pageable) {
        LeaveStatus leaveStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                leaveStatus = LeaveStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Invalid leave status: " + status);
            }
        }
        var page = leaveRequestRepository.search(employeeId, leaveTypeId, leaveStatus, departmentId, from, to, pageable);
        return PageResponse.from(page.map(mapper::toResponse), pageable.getSort().toString());
    }

    public LeaveRequestResponse get(Long id) {
        return mapper.toResponse(load(id));
    }

    public List<LeaveBalanceDto> balances(Long employeeId, int year) {
        loadEmployee(employeeId);
        return leaveTypeRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(type -> balanceFor(employeeId, type, year)).toList();
    }

    public LeaveBalanceDto balanceFor(Long employeeId, LeaveType type, int year) {
        BigDecimal used = leaveRequestRepository.sumApprovedDaysInYear(employeeId, type.getId(), year);
        BigDecimal pending = leaveRequestRepository.sumPendingDaysInYear(employeeId, type.getId(), year);
        BigDecimal quota = type.getAnnualQuota();
        boolean unlimited = !type.isPaid() || quota == null;
        BigDecimal available = unlimited ? null : quota.subtract(used).max(BigDecimal.ZERO);
        return new LeaveBalanceDto(employeeId, type.getId(), type.getName(), year, quota, used, pending,
                available, type.isPaid(), unlimited);
    }

    // ---------- mutations ----------

    @Transactional
    public LeaveRequestResponse apply(Long employeeId, LeaveRequestCreate request, Long actorUserId) {
        Employee employee = loadEmployee(employeeId);
        LeaveType leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> ResourceNotFoundException.of("Leave type", request.leaveTypeId()));
        if (!leaveType.isActive()) throw new BusinessRuleException("Leave type is not active");

        LocalDate start = request.startDate();
        LocalDate end = request.endDate();
        validateDates(start, end);

        if (leaveRequestRepository.existsOverlapping(employeeId, start, end, BLOCKING_OVERLAP_STATUSES, null)) {
            throw new ConflictException("You already have a pending or approved leave request overlapping these dates");
        }

        BigDecimal numberOfDays = BigDecimal.valueOf(ChronoUnit.DAYS.between(start, end) + 1);

        LeaveRequest leaveRequest = new LeaveRequest();
        leaveRequest.setEmployee(employee);
        leaveRequest.setLeaveType(leaveType);
        leaveRequest.setStartDate(start);
        leaveRequest.setEndDate(end);
        leaveRequest.setNumberOfDays(numberOfDays);
        leaveRequest.setReason(request.reason() == null ? null : request.reason().trim());
        leaveRequest.setStatus(LeaveStatus.PENDING);
        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);

        String title = "Leave application submitted";
        String message = employee.getFullName() + " applied for " + leaveType.getName()
                + " from " + start + " to " + end + " (" + numberOfDays.stripTrailingZeros().toPlainString() + " day(s)).";
        notificationService.notifyAdminsAndHr(NotificationType.LEAVE_APPLIED, title, message, "LEAVE", saved.getId());
        if (employee.getUserId() != null) {
            notificationService.notify(employee.getUserId(), NotificationType.LEAVE_APPLIED,
                    title, "Your leave request for " + leaveType.getName() + " (" + start + " to " + end
                            + ") has been submitted and is pending approval.", "LEAVE", saved.getId());
        }
        auditService.record(actorUserId, "LEAVE_APPLIED", "LEAVE", saved.getId(), leaveType.getName());
        return mapper.toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse approve(Long id, Long approverUserId, String remarks) {
        LeaveRequest request = load(id);
        requirePending(request);
        requireNotSelfApproval(request, approverUserId);

        // re-check overlap excluding self, in case other requests were approved meanwhile
        if (leaveRequestRepository.existsOverlapping(request.getEmployee().getId(), request.getStartDate(),
                request.getEndDate(), BLOCKING_OVERLAP_STATUSES, id)) {
            throw new ConflictException("Another pending or approved leave request now overlaps these dates");
        }
        checkBalanceTransactionally(request);

        request.setStatus(LeaveStatus.APPROVED);
        request.setApprovedBy(approverUserId);
        request.setApprovalRemarks(blankToNull(remarks));
        request.setApprovedAt(Instant.now());
        LeaveRequest saved = leaveRequestRepository.save(request);

        syncApprovedLeaveToAttendance(saved);

        if (request.getEmployee().getUserId() != null) {
            notificationService.notify(request.getEmployee().getUserId(), NotificationType.LEAVE_APPROVED,
                    "Leave approved",
                    "Your " + request.getLeaveType().getName() + " request for "
                            + request.getStartDate() + " to " + request.getEndDate() + " was approved."
                            + (remarks == null || remarks.isBlank() ? "" : " Remarks: " + remarks),
                    "LEAVE", id);
        }
        auditService.record(approverUserId, "LEAVE_APPROVED", "LEAVE", id, remarks);
        return mapper.toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse reject(Long id, Long approverUserId, String remarks) {
        LeaveRequest request = load(id);
        requirePending(request);
        requireNotSelfApproval(request, approverUserId);

        request.setStatus(LeaveStatus.REJECTED);
        request.setApprovedBy(approverUserId);
        request.setApprovalRemarks(blankToNull(remarks));
        request.setApprovedAt(Instant.now());
        LeaveRequest saved = leaveRequestRepository.save(request);

        if (request.getEmployee().getUserId() != null) {
            notificationService.notify(request.getEmployee().getUserId(), NotificationType.LEAVE_REJECTED,
                    "Leave rejected",
                    "Your " + request.getLeaveType().getName() + " request for "
                            + request.getStartDate() + " to " + request.getEndDate() + " was rejected."
                            + (remarks == null || remarks.isBlank() ? "" : " Remarks: " + remarks),
                    "LEAVE", id);
        }
        auditService.record(approverUserId, "LEAVE_REJECTED", "LEAVE", id, remarks);
        return mapper.toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse cancel(Long id, Long actorUserId, boolean privileged) {
        LeaveRequest request = load(id);
        requirePending(request);
        Long ownerUserId = request.getEmployee().getUserId();
        boolean owner = ownerUserId != null && ownerUserId.equals(actorUserId);
        if (!owner && !privileged) {
            throw new ForbiddenOperationException("Only the requester can cancel this leave request");
        }
        request.setStatus(LeaveStatus.CANCELLED);
        LeaveRequest saved = leaveRequestRepository.save(request);

        if (ownerUserId != null) {
            notificationService.notify(ownerUserId, NotificationType.LEAVE_CANCELLED,
                    "Leave cancelled", "Your leave request for " + request.getStartDate() + " to "
                            + request.getEndDate() + " was cancelled.", "LEAVE", id);
        }
        auditService.record(actorUserId, "LEAVE_CANCELLED", "LEAVE", id, null);
        return mapper.toResponse(saved);
    }

    // ---------- business rules ----------

    public static void validateDates(LocalDate start, LocalDate end) {
        if (start == null || end == null) throw new BusinessRuleException("Start and end dates are required");
        if (start.isAfter(end)) throw new BusinessRuleException("Start date cannot be after end date");
    }

    /** Pure overlap check exposed for unit tests. */
    public static boolean rangesOverlap(LocalDate start1, LocalDate end1, LocalDate start2, LocalDate end2) {
        return !start1.isAfter(end2) && !end1.isBefore(start2);
    }

    /** Pure balance check exposed for unit tests. Returns remaining after `requested`. */
    public static BigDecimal remainingBalance(BigDecimal quota, BigDecimal alreadyUsed, BigDecimal requested) {
        if (quota == null) return BigDecimal.ZERO;
        return quota.subtract(alreadyUsed).subtract(requested);
    }

    private void checkBalanceTransactionally(LeaveRequest request) {
        LeaveType type = request.getLeaveType();
        if (!type.isPaid() || type.getAnnualQuota() == null) return;   // unpaid / unlimited
        int year = request.getStartDate().getYear();
        BigDecimal used = leaveRequestRepository.sumApprovedDaysInYear(request.getEmployee().getId(), type.getId(), year);
        BigDecimal requested = request.getNumberOfDays();
        if (used.add(requested).compareTo(type.getAnnualQuota()) > 0) {
            BigDecimal remaining = type.getAnnualQuota().subtract(used).max(BigDecimal.ZERO);
            throw new BusinessRuleException("Insufficient leave balance for " + type.getName()
                    + ". Remaining: " + remaining.stripTrailingZeros().toPlainString()
                    + " day(s); requested: " + requested.stripTrailingZeros().toPlainString() + " day(s).");
        }
    }

    private void syncApprovedLeaveToAttendance(LeaveRequest request) {
        LocalDate date = request.getStartDate();
        LocalDate end = request.getEndDate();
        Long employeeId = request.getEmployee().getId();
        while (!date.isAfter(end)) {
            final LocalDate current = date;
            Attendance attendance = attendanceRepository.findByEmployee_IdAndAttendanceDate(employeeId, current)
                    .orElse(null);
            if (attendance == null) {
                attendance = new Attendance();
                attendance.setEmployee(request.getEmployee());
                attendance.setAttendanceDate(current);
                attendance.setStatus(AttendanceStatus.LEAVE);
                attendance.setWorkingHours(BigDecimal.ZERO);
                attendance.setRemarks("Approved leave: " + request.getLeaveType().getName());
                attendanceRepository.save(attendance);
            } else if (attendance.getStatus() != AttendanceStatus.PRESENT && attendance.getStatus() != AttendanceStatus.HALF_DAY) {
                attendance.setStatus(AttendanceStatus.LEAVE);
                attendanceRepository.save(attendance);
            }
            // never overwrite an employee's actual PRESENT / HALF_DAY record
            date = date.plusDays(1);
        }
    }

    private void requirePending(LeaveRequest request) {
        if (request.getStatus() != LeaveStatus.PENDING) {
            throw new ConflictException("Only pending leave requests can be modified; current status: " + request.getStatus());
        }
    }

    private void requireNotSelfApproval(LeaveRequest request, Long approverUserId) {
        Long ownerUserId = request.getEmployee().getUserId();
        if (ownerUserId != null && ownerUserId.equals(approverUserId)) {
            throw new ForbiddenOperationException("Employees cannot approve or reject their own leave requests");
        }
    }

    private LeaveRequest load(Long id) {
        return leaveRequestRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Leave request", id));
    }

    private Employee loadEmployee(Long employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));
        if (employee.getDeletedAt() != null) throw new BusinessRuleException("Employee is not active");
        return employee;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
