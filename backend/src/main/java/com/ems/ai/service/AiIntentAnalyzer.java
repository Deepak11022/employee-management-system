package com.ems.ai.service;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, read-only intent classification shared by the internal and Gemini providers.
 * Never produces SQL; it only picks which authorized read-only data retrieval applies.
 */
public final class AiIntentAnalyzer {

    private AiIntentAnalyzer() {
    }

    public enum Intent {
        EMPLOYEE_COUNT,
        ACTIVE_EMPLOYEE_COUNT,
        ACTIVE_EMPLOYEE_LIST,
        DEPARTMENT_EMPLOYEE_COUNT,
        DEPARTMENT_WITH_MOST_EMPLOYEES,
        JOINED_THIS_MONTH,
        ABSENT_TODAY_COUNT,
        ABSENT_TODAY_LIST,
        PENDING_LEAVE,
        PENDING_LEAVE_COUNT,
        PERSONAL_PENDING_LEAVE,
        MONTHLY_ATTENDANCE,
        COMPARE_ATTENDANCE_DEPARTMENTS,
        MY_LEAVE_BALANCE,
        MY_ATTENDANCE,
        UNSUPPORTED
    }

    public record Analysis(Intent intent, String departmentName, YearMonth month, boolean list) {

        public Analysis(Intent intent) { this(intent, null, YearMonth.now(), false); }
    }

    private static final List<String> MONTH_NAMES = List.of(
            "january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december");

    private static final List<String> MONTH_SHORT = List.of(
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    private static final Pattern ISO_MONTH = Pattern.compile("\\b(\\d{4})-(\\d{1,2})\\b");
    private static final Pattern YEAR_ONLY = Pattern.compile("\\b(20\\d{2})\\b");

    public static Analysis analyze(String question) { return analyze(question, List.of()); }

    public static Analysis analyze(String question, List<String> departmentNames) {
        String q = question == null ? "" : question.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return new Analysis(Intent.UNSUPPORTED);
        YearMonth month = extractMonth(q);

        boolean my = q.contains("my ") || q.startsWith("my") || q.contains("mine");
        boolean pending = q.contains("pending") || q.contains("awaiting") || q.contains("not yet approved");
        boolean leave = q.contains("leave") || q.contains("vacation") || q.contains("time off");
        boolean attendance = q.contains("attendance") || q.contains("present") || q.contains("absent")
                || q.contains("working hours");
        boolean employeeWord = q.contains("employee") || q.contains("staff") || q.contains("worker")
                || q.contains("people") || q.contains("headcount") || q.contains("personnel");

        // ---- personal scope ----
        if (my && (q.contains("leave balance") || q.contains("leave balances") || q.contains("how many leaves")
                || q.contains("remaining leave") || q.contains("leave days"))) {
            return new Analysis(Intent.MY_LEAVE_BALANCE, null, month, false);
        }
        if (my && pending && leave) return new Analysis(Intent.PERSONAL_PENDING_LEAVE, null, month, true);
        if (my && attendance) return new Analysis(Intent.MY_ATTENDANCE, null, month, false);

        // ---- pending leave ----
        if (leave && pending) {
            boolean countOnly = containsAny(q, "how many", "number of", "count of", "total number")
                    && !containsAny(q, "show", "list", "which", "who");
            return new Analysis(countOnly ? Intent.PENDING_LEAVE_COUNT : Intent.PENDING_LEAVE,
                    null, month, !countOnly);
        }

        // ---- attendance across departments ----
        if (attendance && containsAny(q, "across departments", "by department", "per department",
                "department-wise", "department wise", "compare") && q.contains("department")) {
            return new Analysis(Intent.COMPARE_ATTENDANCE_DEPARTMENTS, null, month, false);
        }

        // ---- absent today ----
        if (containsAny(q, "absent today", "absent on today", "absentees today", "absent employees today")
                || (q.contains("absent") && q.contains("today"))) {
            boolean list = containsAny(q, "who is absent", "who are absent", "list absent", "show absent",
                    "which employees", "names", "who");
            boolean count = containsAny(q, "how many", "number of", "count", "total");
            return new Analysis(list && !count ? Intent.ABSENT_TODAY_LIST : Intent.ABSENT_TODAY_COUNT,
                    null, month, list);
        }
        if (q.contains("who is absent") || q.contains("who are absent")) {
            return new Analysis(Intent.ABSENT_TODAY_LIST, null, month, true);
        }

        // ---- monthly attendance summary ----
        if (q.contains("monthly attendance")
                || (q.contains("summar") && q.contains("attendance"))
                || q.contains("attendance summary")
                || (attendance && q.contains("summar"))) {
            return new Analysis(Intent.MONTHLY_ATTENDANCE, null, month, false);
        }

        // ---- joined this month ----
        if (containsAny(q, "joined this month", "joined in", "joined on", "new employees this month",
                "how many employees joined", "employees joined", "joined") && q.contains("month")
                || (q.contains("joined") && q.contains("month"))) {
            return new Analysis(Intent.JOINED_THIS_MONTH, null, month, q.contains("who") || q.contains("list"));
        }

        // ---- which department has the most employees ----
        if (q.contains("which department") && containsAny(q, "most", "highest", "largest", "maximum", "max")
                || containsAny(q, "largest department", "biggest department", "highest headcount",
                        "department with the most", "department with most")
                || (q.contains("which department") && q.contains("headcount"))) {
            return new Analysis(Intent.DEPARTMENT_WITH_MOST_EMPLOYEES, null, month, false);
        }

        // ---- employee count in a named department ----
        if (matchesDepartmentCount(q)) {
            String dept = findDepartmentMentioned(q, departmentNames);
            if (dept != null) {
                boolean activeOnly = q.contains("active");
                // activeOnly is applied by callers; classification stays simple
                return new Analysis(Intent.DEPARTMENT_EMPLOYEE_COUNT, dept, month, activeOnly);
            }
            // named department not (yet) known; still route to department count, caller resolves
            String extracted = extractDepartmentName(q);
            if (extracted != null) {
                return new Analysis(Intent.DEPARTMENT_EMPLOYEE_COUNT, extracted, month, q.contains("active"));
            }
        }

        // ---- active employees ----
        if (containsAny(q, "show active employees", "list active employees", "active employee list",
                "who is active", "active employees")) {
            boolean countOnly = containsAny(q, "how many", "number of", "count");
            if (!countOnly) return new Analysis(Intent.ACTIVE_EMPLOYEE_LIST, null, month, true);
        }
        if (containsAny(q, "how many employees are currently active", "how many employees are active",
                "how many active employees", "how many employees currently active",
                "currently active employees", "active employee count", "count of active employees",
                "number of active employees", "how many employees are currently active?")) {
            return new Analysis(Intent.ACTIVE_EMPLOYEE_COUNT, null, month, false);
        }
        if (q.contains("currently active") || (q.contains("how many") && q.contains("active") && employeeWord)) {
            return new Analysis(Intent.ACTIVE_EMPLOYEE_COUNT, null, month, false);
        }

        // ---- total employee count ----
        if (containsAny(q, "how many employees", "total employees", "employee count", "number of employees",
                "headcount", "how many staff", "how many people")) {
            return new Analysis(Intent.EMPLOYEE_COUNT, null, month, false);
        }

        return new Analysis(Intent.UNSUPPORTED, null, month, false);
    }

    private static boolean matchesDepartmentCount(String q) {
        boolean asksCount = containsAny(q, "how many", "number of", "count of", "total number",
                "employee count", "headcount", "how many employees");
        boolean inDept = containsAny(q, " in ", " in the ", "work in", "working in", "assigned to",
                "department", "team");
        boolean employeeWord = q.contains("employee") || q.contains("staff") || q.contains("worker")
                || q.contains("people") || q.contains("headcount");
        return asksCount && inDept && employeeWord;
    }

    /** Find a known department name/code mentioned in the question (word-boundary match). */
    public static String findDepartmentMentioned(String q, List<String> departmentNames) {
        if (departmentNames == null || departmentNames.isEmpty()) return null;
        for (String name : departmentNames) {
            if (name == null || name.isBlank()) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (matchesWord(q, lower)) return name;
        }
        return null;
    }

    private static boolean matchesWord(String haystack, String word) {
        Pattern p = Pattern.compile("\\b" + Pattern.quote(word) + "\\b");
        return p.matcher(haystack).find();
    }

    private static String extractDepartmentName(String q) {
        Pattern p = Pattern.compile(
                "(?:work(?:ing)? in|in|for|assigned to)\\s+(?:the\\s+)?([a-z0-9 &/_.-]+?)(?:\\s+department|\\s+team)?\\s*\\??$");
        Matcher m = p.matcher(q);
        if (m.find()) {
            String name = m.group(1).trim();
            // strip leading quantifier noise
            name = name.replaceAll("^(?:the\\s+)?", "").trim();
            if (!name.isBlank() && !name.equals("the") && name.length() <= 100) return name;
        }
        return null;
    }

    /** Parse a requested month: explicit YYYY-MM, month name + optional year, 'this month', 'last month'. */
    public static YearMonth extractMonth(String question) {
        String q = question == null ? "" : question.toLowerCase(Locale.ROOT);
        if (q.contains("last month") || q.contains("previous month")) return YearMonth.now().minusMonths(1);
        if (q.contains("next month")) return YearMonth.now().plusMonths(1);
        Matcher iso = ISO_MONTH.matcher(q);
        if (iso.find()) {
            try {
                int year = Integer.parseInt(iso.group(1));
                int mon = Integer.parseInt(iso.group(2));
                if (mon >= 1 && mon <= 12) return YearMonth.of(year, mon);
            } catch (NumberFormatException ignored) { /* fall through */ }
        }
        Integer year = null;
        Matcher y = YEAR_ONLY.matcher(q);
        if (y.find()) {
            try { year = Integer.parseInt(y.group(1)); } catch (NumberFormatException ignored) { /* noop */ }
        }
        for (int i = 0; i < MONTH_NAMES.size(); i++) {
            String full = MONTH_NAMES.get(i);
            String shortName = MONTH_SHORT.get(i);
            if (matchesWord(q, full) || (shortName.length() > 3 && matchesWord(q, shortName))) {
                return YearMonth.of(year != null ? year : YearMonth.now().getYear(), i + 1);
            }
        }
        if (matchesWord(q, "may")) {  // short name clashes; full check above already handles "may"
            return YearMonth.of(year != null ? year : YearMonth.now().getYear(), 5);
        }
        return YearMonth.now();
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) if (haystack.contains(needle)) return true;
        return false;
    }
}
