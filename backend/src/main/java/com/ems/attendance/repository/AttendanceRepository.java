package com.ems.attendance.repository;

import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Optional<Attendance> findByEmployee_IdAndAttendanceDate(Long employeeId, LocalDate attendanceDate);

    boolean existsByEmployee_IdAndAttendanceDate(Long employeeId, LocalDate attendanceDate);

    List<Attendance> findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
            Long employeeId, LocalDate from, LocalDate to);

    List<Attendance> findByAttendanceDate(LocalDate attendanceDate);

    List<Attendance> findByAttendanceDateBetween(LocalDate from, LocalDate to);

    List<Attendance> findByAttendanceDateAndStatus(LocalDate attendanceDate, AttendanceStatus status);

    long countByAttendanceDate(LocalDate attendanceDate);

    long countByAttendanceDateAndStatus(LocalDate attendanceDate, AttendanceStatus status);

    Page<Attendance> findByEmployee_Id(Long employeeId, Pageable pageable);

    @Query("""
            SELECT a FROM Attendance a WHERE
            (:employeeId IS NULL OR a.employee.id = :employeeId) AND
            (:from IS NULL OR a.attendanceDate >= :from) AND
            (:to IS NULL OR a.attendanceDate <= :to) AND
            (:status IS NULL OR a.status = :status) AND
            (:departmentId IS NULL OR a.employee.department.id = :departmentId)
            ORDER BY a.attendanceDate DESC, a.id DESC
            """)
    Page<Attendance> search(@Param("employeeId") Long employeeId,
                            @Param("from") LocalDate from,
                            @Param("to") LocalDate to,
                            @Param("status") AttendanceStatus status,
                            @Param("departmentId") Long departmentId,
                            Pageable pageable);
}
