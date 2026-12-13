package com.ems.reports.controller;

import com.ems.common.util.CsvExporter;
import com.ems.common.util.ExcelExporter;
import com.ems.reports.dto.ReportTable;
import com.ems.reports.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports", description = "Employee, department, attendance, monthly, leave, status reports; CSV + Excel + printable; filters")
@PreAuthorize("@permissionService.isAllowed('REPORTS_VIEW')")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    // ---------- employee ----------

    @GetMapping("/employees")
    public ResponseEntity<?> employees(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String employmentStatus,
            @RequestParam(required = false) String joiningDateFrom,
            @RequestParam(required = false) String joiningDateTo,
            @RequestParam(defaultValue = "json") String format) {
        LocalDate from = parseDate(joiningDateFrom);
        LocalDate to = parseDate(joiningDateTo);
        return respond(reportService.employeeReport(search, departmentId, employmentStatus, from, to),
                format, "employee-report");
    }

    @GetMapping("/employees/department-wise")
    public ResponseEntity<?> departmentWise(@RequestParam(defaultValue = "json") String format) {
        return respond(reportService.departmentWiseEmployeeReport(), format, "department-wise-employee-report");
    }

    @GetMapping("/employees/status")
    public ResponseEntity<?> employeeStatus(@RequestParam(defaultValue = "json") String format) {
        return respond(reportService.employeeStatusReport(), format, "employee-status-report");
    }

    // ---------- attendance ----------

    @GetMapping("/attendance")
    public ResponseEntity<?> attendance(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.attendanceReport(parseDate(from), parseDate(to), departmentId, employeeId, status),
                format, "attendance-report");
    }

    @GetMapping("/attendance/monthly")
    public ResponseEntity<?> monthlyAttendance(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(defaultValue = "json") String format) {
        LocalDate now = LocalDate.now();
        int y = year == null ? now.getYear() : year;
        int m = month == null ? now.getMonthValue() : month;
        return respond(reportService.monthlyAttendanceReport(y, m, departmentId), format, "monthly-attendance-report");
    }

    // ---------- leave ----------

    @GetMapping("/leaves")
    public ResponseEntity<?> leaves(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long leaveTypeId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "json") String format) {
        return respond(reportService.leaveReport(parseDate(from), parseDate(to), departmentId, employeeId,
                leaveTypeId, status), format, "leave-report");
    }

    // Required alias per API inventory
    @GetMapping("/leave")
    public ResponseEntity<?> leaveAlias(@RequestParam(defaultValue = "json") String format) {
        return respond(reportService.leaveReport(null, null, null, null, null, null), format, "leave-report");
    }

    // ---------- export plumbing ----------

    private ResponseEntity<?> respond(ReportTable table, String format, String filenameBase) {
        String fmt = format == null ? "json" : format.trim().toLowerCase();
        return switch (fmt) {
            case "csv" -> download(CsvExporter.toCsv(table.headers(), table.rows()), "text/csv",
                    filenameBase + ".csv");
            case "excel", "xlsx" -> download(ExcelExporter.toExcel(table.title(), table.headers(), table.rows()),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", filenameBase + ".xlsx");
            default -> ResponseEntity.ok(table);
        };
    }

    private ResponseEntity<byte[]> download(byte[] body, String contentType, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentDispositionFormData("attachment", filename);
        headers.setContentLength(body.length);
        return ResponseEntity.ok().headers(headers).body(body);
    }

    private static LocalDate parseDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }
}
