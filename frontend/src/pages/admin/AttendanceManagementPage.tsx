import { Button, Chip, Grid, MenuItem, Paper, TextField } from '@mui/material';
import { useState } from 'react';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { attendanceApi } from '../../api/attendanceApi';
import { employeeApi } from '../../api/employeeApi';
import { Attendance, AttendanceStatus } from '../../types';
import { fmtDateTime, titleCase } from '../../utils/format';
import { toApiError } from '../../api/client';

export function AttendanceManagementPage() {
  const [employeeId, setEmployeeId] = useState<number | null>(null);
  const [status, setStatus] = useState<AttendanceStatus | null>(null);
  const [from, setFrom] = useState(''); const [to, setTo] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);

  // admin marking
  const [markEmployeeId, setMarkEmployeeId] = useState<number | null>(null);
  const [markDate, setMarkDate] = useState(new Date().toISOString().slice(0, 10));
  const [checkInTime, setCheckInTime] = useState('09:00'); const [checkOutTime, setCheckOutTime] = useState('17:00');
  const [markStatus, setMarkStatus] = useState<AttendanceStatus>('PRESENT'); const [remarks, setRemarks] = useState('');
  const [saving, setSaving] = useState(false);

  const { data: employees } = useAsync(() => employeeApi.list({ size: 100 }).then((p) => p.content).catch(() => []), []);
  const { data, loading, error, reload } = useAsync(
    () => attendanceApi.list({ employeeId: employeeId ?? undefined, status: status ?? undefined, from: from || undefined, to: to || undefined, size: 100 }),
    [employeeId, status, from, to]);

  const columns: Column<Attendance>[] = [
    { key: 'employee', label: 'Employee', render: (a) => `${a.employeeName} (${a.employeeCode})` },
    { key: 'department', label: 'Department', render: (a) => a.departmentName ?? '—' },
    { key: 'attendanceDate', label: 'Date', render: (a) => a.attendanceDate },
    { key: 'checkInAt', label: 'Check-in', render: (a) => fmtDateTime(a.checkInAt) },
    { key: 'checkOutAt', label: 'Check-out', render: (a) => fmtDateTime(a.checkOutAt) },
    { key: 'workingHours', label: 'Hours', render: (a) => a.workingHours.toFixed(2) },
    { key: 'status', label: 'Status', render: (a) => <Chip size="small" label={titleCase(a.status)} /> },
    { key: 'remarks', label: 'Remarks', render: (a) => a.remarks ?? '—' },
  ];

  async function mark() {
    if (!markEmployeeId) { setActionError('Select an employee'); return; }
    setSaving(true); setActionError(null);
    try {
      const noTimes = markStatus === 'ABSENT' || markStatus === 'LEAVE';
      await attendanceApi.mark({
        employeeId: markEmployeeId, attendanceDate: markDate,
        checkInTime: noTimes ? null : checkInTime, checkOutTime: noTimes ? null : checkOutTime || null,
        status: markStatus, remarks: remarks || undefined,
      });
      await reload();
    } catch (e) { setActionError(toApiError(e).message); } finally { setSaving(false); }
  }

  return (
    <>
      <PageHeader title="Attendance Management" subtitle="Present / Absent / Half Day / Leave, check-in & check-out, history" />
      {(error || actionError) && <ErrorAlert message={error ?? actionError ?? ''} />}

      <Paper elevation={0} sx={{ p: 2, mb: 2, border: '1px solid', borderColor: 'divider' }}>
        <Grid container spacing={1.5} alignItems="center">
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" select label="Employee" value={markEmployeeId ?? ''} onChange={(e) => setMarkEmployeeId(e.target.value ? Number(e.target.value) : null)}>
            <MenuItem value="">Select…</MenuItem>{(employees ?? []).map((e) => <MenuItem key={e.id} value={e.id}>{e.firstName} {e.lastName}</MenuItem>)}
          </TextField></Grid>
          <Grid item xs={6} sm={3}><TextField fullWidth size="small" label="Date" type="date" value={markDate} onChange={(e) => setMarkDate(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={6} sm={2}><TextField fullWidth size="small" label="Check-in" type="time" value={checkInTime} onChange={(e) => setCheckInTime(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={6} sm={2}><TextField fullWidth size="small" label="Check-out" type="time" value={checkOutTime} onChange={(e) => setCheckOutTime(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={6} sm={2}><TextField fullWidth size="small" select label="Status" value={markStatus} onChange={(e) => setMarkStatus(e.target.value as AttendanceStatus)}>
            {['PRESENT', 'ABSENT', 'HALF_DAY', 'LEAVE'].map((s) => <MenuItem key={s} value={s}>{titleCase(s)}</MenuItem>)}
          </TextField></Grid>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" label="Remarks" value={remarks} onChange={(e) => setRemarks(e.target.value)} /></Grid>
          <Grid item xs={12} sm={2}><Button variant="contained" fullWidth disabled={saving} onClick={mark}>{saving ? 'Saving…' : 'Mark Attendance'}</Button></Grid>
        </Grid>
      </Paper>

      <Paper elevation={0} sx={{ p: 2, mb: 2, border: '1px solid', borderColor: 'divider' }}>
        <Grid container spacing={1.5}>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" select label="Filter employee" value={employeeId ?? ''} onChange={(e) => setEmployeeId(e.target.value ? Number(e.target.value) : null)}>
            <MenuItem value="">All employees</MenuItem>{(employees ?? []).map((e) => <MenuItem key={e.id} value={e.id}>{e.firstName} {e.lastName}</MenuItem>)}
          </TextField></Grid>
          <Grid item xs={6} sm={3}><TextField fullWidth size="small" select label="Status" value={status ?? ''} onChange={(e) => setStatus((e.target.value || null) as AttendanceStatus | null)}>
            <MenuItem value="">All statuses</MenuItem>{['PRESENT', 'ABSENT', 'HALF_DAY', 'LEAVE'].map((s) => <MenuItem key={s} value={s}>{titleCase(s)}</MenuItem>)}
          </TextField></Grid>
          <Grid item xs={6} sm={2}><TextField fullWidth size="small" label="From" type="date" value={from} onChange={(e) => setFrom(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
          <Grid item xs={6} sm={2}><TextField fullWidth size="small" label="To" type="date" value={to} onChange={(e) => setTo(e.target.value)} InputLabelProps={{ shrink: true }} /></Grid>
        </Grid>
      </Paper>

      <DataTable columns={columns} rows={data?.content ?? []} loading={loading} keyOf={(a) => a.id} emptyTitle="No attendance records" />
    </>
  );
}
