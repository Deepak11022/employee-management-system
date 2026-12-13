package com.ems.reports.dto;

import java.util.List;

public record ReportTable(String title, List<String> headers, List<List<String>> rows) {
}
