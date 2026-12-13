import { Grid, Paper, Typography } from '@mui/material';
import PeopleIcon from '@mui/icons-material/People';
import PeopleAltIcon from '@mui/icons-material/PeopleAlt';
import PersonOffIcon from '@mui/icons-material/PersonOff';
import ApartmentIcon from '@mui/icons-material/Apartment';
import EventAvailableIcon from '@mui/icons-material/EventAvailable';
import BeachAccessIcon from '@mui/icons-material/BeachAccess';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { StatCard } from '../../components/dashboard/StatCard';
import { ChartCard } from '../../components/dashboard/ChartCard';
import { DataTable, Column } from '../../components/tables/DataTable';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { dashboardApi } from '../../api/dashboardApi';
import { Activity } from '../../types';
import { fmtDateTime, titleCase } from '../../utils/format';

export function AdminDashboardPage() {
  const { data, loading, error } = useAsync(() => dashboardApi.admin(), []);
  const activityColumns: Column<Activity>[] = [
    { key: 'action', label: 'Activity', render: (a) => titleCase(a.action) },
    { key: 'entityType', label: 'Entity', render: (a) => titleCase(a.entityType) },
    { key: 'details', label: 'Details', render: (a) => a.details ?? '—' },
    { key: 'timestamp', label: 'When', render: (a) => fmtDateTime(a.timestamp) },
  ];
  return (
    <>
      <PageHeader title="Admin Dashboard" subtitle="Organization-wide insights" />
      {error && <ErrorAlert message={error} />}
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Total Employees" value={data?.totalEmployees ?? 0} icon={<PeopleIcon />} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Active" value={data?.activeEmployees ?? 0} icon={<PeopleAltIcon />} color="success.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Inactive" value={data?.inactiveEmployees ?? 0} icon={<PersonOffIcon />} color="error.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Departments" value={data?.totalDepartments ?? 0} icon={<ApartmentIcon />} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Today's Attendance" value={data?.todaysAttendance.present ?? 0} subtitle={`of ${data?.todaysAttendance.totalActiveEmployees ?? 0} active; rate ${data?.todaysAttendance.attendanceRatePercent ?? 0}%`} icon={<EventAvailableIcon />} /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="On Leave Today" value={data?.employeesOnLeave ?? 0} icon={<BeachAccessIcon />} color="warning.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Absent Today" value={data?.todaysAttendance.absent ?? 0} color="error.main" /></Grid>
        <Grid item xs={12} sm={6} md={3}><StatCard title="Checked Out" value={data?.todaysAttendance.checkedOut ?? 0} /></Grid>
      </Grid>
      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid item xs={12} lg={8}>
          <ChartCard title="Attendance Trend (last 14 days)">
            <ResponsiveContainer><BarChart data={data?.attendanceChart ?? []}>
              <CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="date" fontSize={11} /><YAxis allowDecimals={false} /><Tooltip /><Legend />
              <Bar dataKey="present" fill="#43a047" name="Present" /><Bar dataKey="absent" fill="#e53935" name="Absent" /><Bar dataKey="halfDay" fill="#fb8c00" name="Half day" /><Bar dataKey="leave" fill="#1e88e5" name="Leave" />
            </BarChart></ResponsiveContainer>
          </ChartCard>
        </Grid>
        <Grid item xs={12} lg={4}>
          <ChartCard title="Department-wise Employees" height={300}>
            {(data?.departmentWiseEmployeeStats ?? []).length === 0 ? <Typography color="text.secondary">No departments</Typography> : (
              <ResponsiveContainer><BarChart layout="vertical" data={(data?.departmentWiseEmployeeStats ?? []).slice(0, 8)} margin={{ left: 24 }}>
                <XAxis type="number" allowDecimals={false} /><YAxis type="category" dataKey="departmentName" width={90} fontSize={11} /><Tooltip />
                <Bar dataKey="totalEmployees" fill="#1565c0" name="Employees" />
              </BarChart></ResponsiveContainer>)}
          </ChartCard>
        </Grid>
      </Grid>
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
        <Typography variant="subtitle1" fontWeight={600} sx={{ p: 2 }}>Recent Employee Activities</Typography>
        <DataTable columns={activityColumns} rows={data?.recentEmployeeActivities ?? []} loading={loading} keyOf={(a) => a.id} emptyTitle="No recent activity" />
      </Paper>
    </>
  );
}
