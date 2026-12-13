import { Box, Card, CardContent, Grid, Paper, Typography } from '@mui/material';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { Loading } from '../../components/feedback/Loading';
import { useAsync } from '../../hooks/useAsync';
import { employeeApi } from '../../api/employeeApi';
import { fmtDate, titleCase } from '../../utils/format';

export function MyProfilePage() {
  const { data: employee, loading, error } = useAsync(() => employeeApi.me(), []);
  if (loading) return <Loading />;
  if (error) return <ErrorAlert message={error} />;
  if (!employee) return null;
  const fields: [string, string][] = [
    ['Employee ID', String(employee.id)], ['Employee Code', employee.employeeCode],
    ['Name', `${employee.firstName} ${employee.lastName}`], ['Email', employee.email], ['Phone', employee.phone ?? '—'],
    ['Date of Birth', fmtDate(employee.dateOfBirth)], ['Gender', employee.gender ? titleCase(employee.gender) : '—'],
    ['Address', employee.address ?? '—'], ['Joining Date', fmtDate(employee.joiningDate)], ['Designation', employee.designation],
    ['Department', employee.departmentName ?? '—'], ['Employment Type', titleCase(employee.employmentType)],
    ['Employment Status', titleCase(employee.employmentStatus)], ['Manager', employee.managerName ?? '—'],
    ['Created At', fmtDate(employee.createdAt)], ['Updated At', fmtDate(employee.updatedAt)],
  ];
  return (
    <>
      <PageHeader title="My Profile" subtitle="Your personal information" />
      <Paper elevation={0} sx={{ p: 3, border: '1px solid', borderColor: 'divider' }}>
        <Grid container spacing={3}>
          <Grid item xs={12} md={3} sx={{ textAlign: 'center' }}><Card elevation={0}><CardContent>
            {employee.profileImage ? <img src={employee.profileImage} alt="Profile" style={{ width: 120, height: 120, borderRadius: '50%', objectFit: 'cover' }} /> : <Typography variant="h3">{employee.firstName[0]}{employee.lastName[0]}</Typography>}
          </CardContent></Card></Grid>
          <Grid item xs={12} md={9}><Grid container spacing={2}>{fields.map(([l, v]) => (
            <Grid item xs={12} sm={6} key={l}><Typography variant="caption" color="text.secondary">{l}</Typography><Typography variant="body2">{v}</Typography></Grid>
          ))}</Grid></Grid>
        </Grid>
      </Paper>
      <Box sx={{ mt: 2 }} />
    </>
  );
}
