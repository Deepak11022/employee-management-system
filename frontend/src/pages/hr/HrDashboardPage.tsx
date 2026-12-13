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
import { Activity, LeaveRequest } from '../../types';
import { fmtDate, fmtDateTime, titleCase } from '../../utils/format';

export function HrDashboardPage() {
  const { data, loading, error } = useAsync(() => dashboardApi.hr(), []);
  const pendingColumns: Column<LeaveRequest>[] = [
    { key: 'employeeName', label: 'Employee' }, { key: 'leaveTypeName', label: 'Type' },
    { key: 'startDate', label: 'From', render: (l) => fmtDate(l.startDate) }, { key: 'endDate', label: 'To', render: (l) => fmtDate(l.endDate) },
    { key: 'numberOfDays', label: 'Days' }, { key: 'createdAt', label: 'Requested', render: (l) => fmtDateTime(l.createdAt) },
  ];
  const activityColumns: Column<Activity>[] = [
    { key: 'action', label: 'Activity', render: (a) => titleCase(a.action) },
    { key: 'entityType', label: 'Entity', render: (a) => titleCase(a.entityType) },
    { key: 'timestamp', label: 'When', render: (a) => fmtDateTime(a.timestamp) },
  ];
  return (
    <>
      <PageHeader title="HR Dashboard" subtitle="People, attendance, leave, departments" actions={<Button component={Link} to="/hr/leave" variant="contained">Review pending leave</Button>} />
      {error && <ErrorAlert message={error} />}
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Total Employees" value={data?.employeeStatistics.totalEmployees ?? 0} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Active" value={data?.employeeStatistics.activeEmployees ?? 0} color="success.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Inactive" value={data?.employeeStatistics.inactiveEmployees ?? 0} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Pending Leave" value={data?.pendingLeaveRequests ?? 0} color="warning.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Present Today" value={data?.attendanceOverview.present ?? 0} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Absent Today" value={data?.attendanceOverview.absent ?? 0} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="On Leave Today" value={data?.attendanceOverview.leave ?? 0} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Departments" value={data?.employeeStatistics.totalDepartments ?? 0} /></Grid>
      </Grid>
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} lg={5}>
          <ChartCard title="Department Statistics" height={280}>
            <ResponsiveContainer><BarChart data={(data?.departmentStatistics ?? []).slice(0, 8)}>
              <CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="departmentCode" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip />
              <Bar dataKey="totalEmployees" name="Total" fill="#1565c0" /><Bar dataKey="activeEmployees" name="Active" fill="#43a047" />
            </BarChart></ResponsiveContainer>
          </ChartCard>
        </Grid>
        <Grid item xs={12} lg={7}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', height: '100%' }}>
            <Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Pending Leave Requests</Typography>
            <DataTable columns={pendingColumns} rows={data?.pendingLeave ?? []} loading={loading} keyOf={(l) => l.id} emptyTitle="No pending requests" />
          </Paper>
        </Grid>
      </Grid>
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
        <Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Recent Activities</Typography>
        <DataTable columns={activityColumns} rows={data?.recentActivities ?? []} keyOf={(a) => a.id} emptyTitle="No recent activity" />
      </Paper>
    </>
  );
}
