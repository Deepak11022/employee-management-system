package com.ems.leave.repository;

import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    List<LeaveRequest> findByEmployee_IdOrderByCreatedAtDesc(Long employeeId);

    List<LeaveRequest> findByEmployee_IdAndStatus(Long employeeId, LeaveStatus status);

    List<LeaveRequest> findByStatusOrderByCreatedAtDesc(LeaveStatus status);

    long countByStatus(LeaveStatus status);

    @Query("""
            SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END FROM LeaveRequest l
            WHERE l.employee.id = :employeeId
            AND l.status IN :statuses
            AND l.startDate <= :endDate
            AND l.endDate >= :startDate
            AND (:excludeId IS NULL OR l.id <> :excludeId)
            """)
    boolean existsOverlapping(@Param("employeeId") Long employeeId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate,
                              @Param("statuses") Collection<LeaveStatus> statuses,
                              @Param("excludeId") Long excludeId);

    @Query("""
            SELECT COALESCE(SUM(l.numberOfDays), 0) FROM LeaveRequest l
            WHERE l.employee.id = :employeeId
            AND l.leaveType.id = :leaveTypeId
            AND l.status = com.ems.leave.entity.LeaveStatus.APPROVED
            AND EXTRACT(YEAR FROM l.startDate) = :year
            """)
    BigDecimal sumApprovedDaysInYear(@Param("employeeId") Long employeeId,
                                     @Param("leaveTypeId") Long leaveTypeId,
                                     @Param("year") int year);

    @Query("""
            SELECT COALESCE(SUM(l.numberOfDays), 0) FROM LeaveRequest l
            WHERE l.employee.id = :employeeId
            AND l.leaveType.id = :leaveTypeId
            AND l.status = com.ems.leave.entity.LeaveStatus.PENDING
            AND EXTRACT(YEAR FROM l.startDate) = :year
            """)
    BigDecimal sumPendingDaysInYear(@Param("employeeId") Long employeeId,
                                    @Param("leaveTypeId") Long leaveTypeId,
                                    @Param("year") int year);

    @Query("""
            SELECT l FROM LeaveRequest l WHERE
            (:employeeId IS NULL OR l.employee.id = :employeeId) AND
            (:leaveTypeId IS NULL OR l.leaveType.id = :leaveTypeId) AND
            (:status IS NULL OR l.status = :status) AND
            (:departmentId IS NULL OR l.employee.department.id = :departmentId) AND
            (:from IS NULL OR l.endDate >= :from) AND
            (:to IS NULL OR l.startDate <= :to)
            ORDER BY l.createdAt DESC
            """)
    Page<LeaveRequest> search(@Param("employeeId") Long employeeId,
                              @Param("leaveTypeId") Long leaveTypeId,
                              @Param("status") LeaveStatus status,
                              @Param("departmentId") Long departmentId,
                              @Param("from") LocalDate from,
                              @Param("to") LocalDate to,
                              Pageable pageable);

    List<LeaveRequest> findByStartDateLessThanEqualAndEndDateGreaterThanEqual(LocalDate date, LocalDate date2);
}
