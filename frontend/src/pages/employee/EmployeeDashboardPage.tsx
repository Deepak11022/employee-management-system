import { Button, Grid, Paper, Typography } from '@mui/material';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { StatCard } from '../../components/dashboard/StatCard';
import { ChartCard } from '../../components/dashboard/ChartCard';
import { DataTable, Column } from '../../components/tables/DataTable';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { dashboardApi } from '../../api/dashboardApi';
import { attendanceApi } from '../../api/attendanceApi';
import { LeaveBalance, Notification } from '../../types';
import { fmtDateTime } from '../../utils/format';

export function EmployeeDashboardPage() {
  const { data, loading, error, reload } = useAsync(() => dashboardApi.employee(), []);
  const today = data?.todaysAttendance;

  const balanceColumns: Column<LeaveBalance>[] = [
    { key: 'leaveTypeName', label: 'Leave type' },
    { key: 'annualQuota', label: 'Quota', render: (b) => b.annualQuota ?? (b.unlimited ? 'Unlimited' : '—') },
    { key: 'usedDays', label: 'Used', render: (b) => b.usedDays },
    { key: 'pendingDays', label: 'Pending', render: (b) => b.pendingDays },
    { key: 'availableDays', label: 'Available', render: (b) => b.unlimited ? 'Unlimited' : (b.availableDays ?? '—') },
  ];
  const notificationColumns: Column<Notification>[] = [
    { key: 'title', label: 'Notification' }, { key: 'message', label: 'Message' },
    { key: 'createdAt', label: 'When', render: (n) => fmtDateTime(n.createdAt) },
  ];
  const monthlyChart = data ? [
    { name: 'Present', days: data.monthlyAttendance.presentDays },
    { name: 'Absent', days: data.monthlyAttendance.absentDays },
    { name: 'Half day', days: data.monthlyAttendance.halfDayDays },
    { name: 'Leave', days: data.monthlyAttendance.leaveDays },
  ] : [];

  return (
    <>
      <PageHeader title={`Welcome${data?.profile.firstName ? `, ${data.profile.firstName}` : ''}`} subtitle="Your personal dashboard"
        actions={<>
          <Button variant="contained" disabled={!data || data.checkedIn && data.checkedOut || data.checkedIn}
            onClick={async () => { try { await attendanceApi.checkIn(); await reload(); } catch { /* error shown by hook on reload; surface inline */ } }}>
            Check in
          </Button>
          <Button variant="outlined" disabled={!data?.checkedIn || data.checkedOut}
            onClick={async () => { try { await attendanceApi.checkOut(); await reload(); } catch { /* noop */ } }}>
            Check out
          </Button>
          <Button component={Link} to="/employee/apply-leave" variant="outlined">Apply leave</Button>
        </>} />
      {error && <ErrorAlert message={error} />}
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Employee Code" value={data?.profile.employeeCode ?? '—'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Designation" value={data?.profile.designation ?? '—'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Department" value={data?.profile.departmentName ?? '—'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Status" value={data?.profile.employmentStatus ?? '—'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Today" value={today?.status ?? 'No record'} subtitle={today?.checkInAt ? `In ${fmtDateTime(today.checkInAt)}` : 'Not checked in'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Checked In" value={data?.checkedIn ? 'Yes' : 'No'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Checked Out" value={data?.checkedOut ? 'Yes' : 'No'} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="This month hours" value={data?.monthlyAttendance.totalWorkingHours.toFixed(1) ?? '0'} /></Grid>
      </Grid>
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} lg={6}>
          <ChartCard title="Monthly Attendance" height={260}>
            <ResponsiveContainer><BarChart data={monthlyChart}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="name" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip /><Bar dataKey="days" fill="#1565c0" /></BarChart></ResponsiveContainer>
          </ChartCard>
        </Grid>
        <Grid item xs={12} lg={6}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 0, height: '100%' }}>
            <Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Leave Request Status</Typography>
            <Grid container spacing={1} sx={{ px: 2, pb: 2 }}>
              <Grid item xs={6}><StatCard title="Pending" value={data?.leaveRequestStatus.pending ?? 0} /></Grid>
              <Grid item xs={6}><StatCard title="Approved" value={data?.leaveRequestStatus.approved ?? 0} /></Grid>
              <Grid item xs={6}><StatCard title="Rejected" value={data?.leaveRequestStatus.rejected ?? 0} /></Grid>
              <Grid item xs={6}><StatCard title="Cancelled" value={data?.leaveRequestStatus.cancelled ?? 0} /></Grid>
            </Grid>
          </Paper>
        </Grid>
      </Grid>
      <Grid container spacing={2}>
        <Grid item xs={12} lg={6}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}><Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Leave Balance</Typography>
            <DataTable columns={balanceColumns} rows={data?.leaveBalance ?? []} keyOf={(b) => b.leaveTypeId} emptyTitle="No leave types" /></Paper>
        </Grid>
        <Grid item xs={12} lg={6}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}><Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Recent Notifications</Typography>
            <DataTable columns={notificationColumns} rows={data?.recentNotifications ?? []} keyOf={(n) => n.id} emptyTitle="No notifications" /></Paper>
        </Grid>
      </Grid>
      {loading && null}
    </>
  );
}
