import { Button, Card, CardContent, Chip, Grid, Paper, Typography } from '@mui/material';
import { Link, useParams } from 'react-router-dom';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { Loading } from '../../components/feedback/Loading';
import { useAsync } from '../../hooks/useAsync';
import { employeeApi } from '../../api/employeeApi';
import { fmtDate, titleCase } from '../../utils/format';

export function EmployeeDetailsPage({ basePath = '/admin' }: { basePath?: string }) {
  const { id } = useParams<{ id: string }>();
  const employeeId = Number(id);
  const { data: employee, loading, error } = useAsync(() => employeeApi.get(employeeId), [employeeId]);
  if (loading) return <Loading />;
  if (error) return <ErrorAlert message={error} />;
  if (!employee) return null;

  const fields: [string, string][] = [
    ['Employee ID', String(employee.id)], ['Employee Code', employee.employeeCode],
    ['Full Name', `${employee.firstName} ${employee.lastName}`], ['Email', employee.email],
    ['Phone', employee.phone ?? '—'], ['Date of Birth', fmtDate(employee.dateOfBirth)],
    ['Gender', employee.gender ? titleCase(employee.gender) : '—'], ['Address', employee.address ?? '—'],
    ['Joining Date', fmtDate(employee.joiningDate)], ['Designation', employee.designation],
    ['Department', employee.departmentName ?? '—'], ['Employment Type', titleCase(employee.employmentType)],
    ['Employment Status', titleCase(employee.employmentStatus)], ['Manager', employee.managerName ?? '—'],
    ['Profile Image', employee.profileImage ?? '—'], ['Created At', fmtDate(employee.createdAt)], ['Updated At', fmtDate(employee.updatedAt)],
  ];

  return (
    <>
      <PageHeader title={`${employee.firstName} ${employee.lastName}`} subtitle={employee.employeeCode}
        actions={<>
          <Button component={Link} to={`${basePath}/employees/${employee.id}/edit`} variant="outlined">Edit</Button>
          <Chip label={titleCase(employee.employmentStatus)} color={employee.employmentStatus === 'ACTIVE' ? 'success' : 'default'} />
        </>} />
      <Paper elevation={0} sx={{ p: 3, border: '1px solid', borderColor: 'divider' }}>
        <Grid container spacing={3}>
          <Grid item xs={12} md={3} sx={{ textAlign: 'center' }}>
            <Card elevation={0}><CardContent>
              {employee.profileImage ? <img src={employee.profileImage} alt="Profile" style={{ width: 120, height: 120, borderRadius: '50%', objectFit: 'cover' }} />
                : <Typography variant="h3" color="primary.main">{employee.firstName[0]}{employee.lastName[0]}</Typography>}
              <Typography fontWeight={600} sx={{ mt: 1 }}>{employee.firstName} {employee.lastName}</Typography>
              <Typography variant="body2" color="text.secondary">{employee.designation}</Typography>
            </CardContent></Card>
          </Grid>
          <Grid item xs={12} md={9}>
            <Grid container spacing={2}>
              {fields.map(([label, value]) => (
                <Grid item xs={12} sm={6} key={label}>
                  <Typography variant="caption" color="text.secondary">{label}</Typography>
                  <Typography variant="body2" sx={{ wordBreak: 'break-word' }}>{value}</Typography>
                </Grid>
              ))}
            </Grid>
          </Grid>
        </Grid>
      </Paper>
    </>
  );
}
