import { Button, Grid, MenuItem, Paper, TextField } from '@mui/material';
import PrintIcon from '@mui/icons-material/Print';
import DownloadIcon from '@mui/icons-material/Download';
import { useState } from 'react';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { reportApi } from '../../api/reportApi';
import { ReportTable } from '../../types';
import { toApiError } from '../../api/client';

type ReportKind = 'employees' | 'department-wise' | 'attendance' | 'monthly' | 'leaves' | 'status';

export function ReportsPage() {
  const [kind, setKind] = useState<ReportKind>('employees');
  const [from, setFrom] = useState(''); const [to, setTo] = useState('');
  const [departmentId, setDepartmentId] = useState(''); const [employeeId, setEmployeeId] = useState('');
  const [year, setYear] = useState(String(new Date().getFullYear())); const [month, setMonth] = useState(String(new Date().getMonth() + 1));
  const [report, setReport] = useState<ReportTable | null>(null);
  const [loading, setLoading] = useState(false); const [error, setError] = useState<string | null>(null);

  function query(): Record<string, string | number | undefined> {
    return { from: from || undefined, to: to || undefined, departmentId: departmentId ? Number(departmentId) : undefined, employeeId: employeeId ? Number(employeeId) : undefined };
  }

  async function run() {
    setLoading(true); setError(null);
    try {
      let table: ReportTable;
      switch (kind) {
        case 'employees': table = await reportApi.employees(query()); break;
        case 'department-wise': table = await reportApi.departmentWise(); break;
        case 'attendance': table = await reportApi.attendance(query()); break;
        case 'monthly': table = await reportApi.monthlyAttendance({ year: Number(year), month: Number(month), departmentId: departmentId ? Number(departmentId) : undefined }); break;
        case 'leaves': table = await reportApi.leaves(query()); break;
        case 'status': table = await reportApi.employeeStatus(); break;
      }
      setReport(table);
    } catch (e) { setError(toApiError(e).message); } finally { setLoading(false); }
  }

  function endpoint(): string {
    switch (kind) {
      case 'employees': return '/reports/employees';
      case 'department-wise': return '/reports/employees/department-wise';
      case 'attendance': return '/reports/attendance';
      case 'monthly': return '/reports/attendance/monthly';
      case 'leaves': return '/reports/leaves';
      case 'status': return '/reports/employees/status';
    }
  }
  function exportParams(): Record<string, string | number | undefined> {
    return kind === 'monthly' ? { year: Number(year), month: Number(month), departmentId: departmentId ? Number(departmentId) : undefined } : query();
  }
  async function download(format: 'csv' | 'excel') {
    setError(null);
    try { await reportApi.download(endpoint(), exportParams(), format, `${kind}-report.${format === 'csv' ? 'csv' : 'xlsx'}`); }
    catch (e) { setError(toApiError(e).message); }
  }
  function print() { window.print(); }

  const columns: Column<string[]>[] = (report?.headers ?? []).map((h, i) => ({ key: String(i), label: h, render: (row) => row[i] ?? '' }));

  return (
    <>
      <PageHeader title="Reports & Analytics" subtitle="Employee, department, attendance, monthly, leave, status; CSV + Excel + printable; filters"
        actions={<><Button startIcon={<DownloadIcon />} onClick={() => download('csv')}>CSV</Button><Button startIcon={<DownloadIcon />} onClick={() => download('excel')}>Excel</Button><Button startIcon={<PrintIcon />} onClick={print}>Print</Button></>} />
      {error && <ErrorAlert message={error} />}
      <Paper elevation={0} sx={{ p: 2, mb: 2, border: '1px solid', borderColor: 'divider' }} className="no-print">
        <Grid container spacing={1.5}>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" select label="Report" value={kind} onChange={(e) => setKind(e.target.value as ReportKind)}>
            <MenuItem value="employees">Employee Report</MenuItem><MenuItem value="department-wise">Department-wise Employees</MenuItem>
            <MenuItem value="attendance">Attendance Report</MenuItem><MenuItem value="monthly">Monthly Attendance</MenuItem>
            <MenuItem value="leaves">Leave Report</MenuItem><MenuItem value="status">Employee Status</MenuItem>
          </TextField></Grid>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" label="From" type="date" value={from} onChange={(e) => setFrom(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" label="To" type="date" value={to} onChange={(e) => setTo(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" label="Department ID" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)} /></Grid>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" label="Employee ID" value={employeeId} onChange={(e) => setEmployeeId(e.target.value)} /></Grid>
          {kind === 'monthly' && <><Grid item xs={6} sm={2}><TextField fullWidth size="small" label="Year" value={year} onChange={(e) => setYear(e.target.value)} /></Grid><Grid item xs={6} sm={2}><TextField fullWidth size="small" label="Month" value={month} onChange={(e) => setMonth(e.target.value)} /></Grid></>}
          <Grid item xs={12}><Button variant="contained" disabled={loading} onClick={run}>{loading ? 'Generating…' : 'Generate Report'}</Button></Grid>
        </Grid>
      </Paper>
      <h1 style={{ display: 'none' }} className="print-only">{report?.title}</h1>
      <DataTable columns={columns} rows={report?.rows ?? []} keyOf={(row) => row.join('|').slice(0, 64)} emptyTitle="No report generated" emptyMessage="Choose filters and click Generate Report." />
    </>
  );
}
