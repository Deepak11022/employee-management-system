import { Button, Chip, Grid, Paper, Typography } from '@mui/material';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { StatCard } from '../../components/dashboard/StatCard';
import { ChartCard } from '../../components/dashboard/ChartCard';
import { DataTable, Column } from '../../components/tables/DataTable';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { attendanceApi } from '../../api/attendanceApi';
import { Attendance } from '../../types';
import { fmtDateTime, titleCase } from '../../utils/format';

export function MyAttendancePage() {
  const now = new Date();
  const year = now.getFullYear(); const month = now.getMonth() + 1;
  const { data: history, loading, error, reload } = useAsync(() => attendanceApi.my(), []);
  const { data: summary } = useAsync(() => attendanceApi.summary(undefined, year, month), []);
  const { data: today } = useAsync(() => attendanceApi.myToday(), []);

  const columns: Column<Attendance>[] = [
    { key: 'attendanceDate', label: 'Date', render: (a) => a.attendanceDate },
    { key: 'checkInAt', label: 'Check-in', render: (a) => fmtDateTime(a.checkInAt) },
    { key: 'checkOutAt', label: 'Check-out', render: (a) => fmtDateTime(a.checkOutAt) },
    { key: 'workingHours', label: 'Hours', render: (a) => a.workingHours.toFixed(2) },
    { key: 'status', label: 'Status', render: (a) => <Chip size="small" label={titleCase(a.status)} /> },
    { key: 'remarks', label: 'Remarks', render: (a) => a.remarks ?? '—' },
  ];
  const monthlyChart = summary ? [
    { name: 'Present', days: summary.presentDays }, { name: 'Absent', days: summary.absentDays },
    { name: 'Half day', days: summary.halfDayDays }, { name: 'Leave', days: summary.leaveDays },
  ] : [];

  return (
    <>
      <PageHeader title="My Attendance" subtitle="Check-in / check-out, history, monthly summary" actions={<>
        <Button variant="contained" disabled={!!today?.checkInAt} onClick={async () => { await attendanceApi.checkIn(); await reload(); }}>Check in</Button>
        <Button variant="outlined" disabled={!today?.checkInAt || !!today?.checkOutAt} onClick={async () => { await attendanceApi.checkOut(); await reload(); }}>Check out</Button>
      </>} />
      {error && <ErrorAlert message={error} />}
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} sm={4}><StatCard title="Present this month" value={summary?.presentDays ?? 0} /></Grid>
        <Grid item xs={12} sm={4}><StatCard title="Absent" value={summary?.absentDays ?? 0} /></Grid>
        <Grid item xs={12} sm={4}><StatCard title="Leave" value={summary?.leaveDays ?? 0} /></Grid>
      </Grid>
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} md={5}><ChartCard title="Monthly Summary" height={260}>
          <ResponsiveContainer><BarChart data={monthlyChart}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="name" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip /><Bar dataKey="days" fill="#1565c0" /></BarChart></ResponsiveContainer>
        </ChartCard></Grid>
        <Grid item xs={12} md={7}><Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 2 }}>
          <Typography variant="subtitle1" fontWeight={600} gutterBottom>Total working hours</Typography>
          <Typography variant="h4">{summary?.totalWorkingHours.toFixed(2) ?? '0.00'}</Typography>
        </Paper></Grid>
      </Grid>
      <DataTable columns={columns} rows={history ?? []} loading={loading} keyOf={(a) => a.id} emptyTitle="No attendance records" />
    </>
  );
}
