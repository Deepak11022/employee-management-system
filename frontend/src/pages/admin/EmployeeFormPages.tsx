import { useState } from 'react';
import { Paper } from '@mui/material';
import { useNavigate, useParams } from 'react-router-dom';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { EmployeeForm, EmployeeFormValues } from '../../components/forms/EmployeeForm';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { Loading } from '../../components/feedback/Loading';
import { useAsync } from '../../hooks/useAsync';
import { departmentApi } from '../../api/departmentApi';
import { designationApi } from '../../api/designationApi';
import { employeeApi, EmployeePayload } from '../../api/employeeApi';
import { toApiError } from '../../api/client';

function toPayload(v: EmployeeFormValues, includePassword: boolean): EmployeePayload {
  return {
    employeeCode: v.employeeCode || undefined,
    firstName: v.firstName, lastName: v.lastName, email: v.email,
    phone: v.phone || null, dateOfBirth: v.dateOfBirth || null, gender: v.gender || null,
    address: v.address || null, joiningDate: v.joiningDate, designation: v.designation,
    departmentId: v.departmentId ? Number(v.departmentId) : null, employmentType: v.employmentType,
    employmentStatus: v.employmentStatus, managerId: v.managerId ? Number(v.managerId) : null,
    profileImage: v.profileImage || null,
    ...(includePassword ? { password: v.password ?? '' } : {}),
  };
}

export function AddEmployeePage() {
  const navigate = useNavigate();
  const { data: departments } = useAsync(() => departmentApi.list(), []);
  const { data: designations } = useAsync(() => designationApi.list(), []);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  return (
    <>
      <PageHeader title="Add Employee" subtitle="Create a new employee record and login account" />
      {error && <ErrorAlert message={error} />}
      <Paper elevation={0} sx={{ p: 3, border: '1px solid', borderColor: 'divider' }}>
        <EmployeeForm mode="create" departments={departments ?? []} designations={designations ?? []} submitting={submitting}
          onCancel={() => navigate(-1)}
          onSubmit={async (values) => {
            setSubmitting(true); setError(null);
            try { await employeeApi.create(toPayload(values, true)); navigate('..'); }
            catch (e) { setError(toApiError(e).message); } finally { setSubmitting(false); }
          }} />
      </Paper>
    </>
  );
}

export function EditEmployeePage() {
  const { id } = useParams<{ id: string }>();
  const employeeId = Number(id);
  const navigate = useNavigate();
  const { data: departments } = useAsync(() => departmentApi.list(), []);
  const { data: designations } = useAsync(() => designationApi.list(), []);
  const { data: employee, loading, error } = useAsync(() => employeeApi.get(employeeId), [employeeId]);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  if (loading) return <Loading />;
  if (error) return <ErrorAlert message={error} />;
  return (
    <>
      <PageHeader title="Edit Employee" subtitle={employee ? `${employee.firstName} ${employee.lastName}` : ''} />
      {submitError && <ErrorAlert message={submitError} />}
      <Paper elevation={0} sx={{ p: 3, border: '1px solid', borderColor: 'divider' }}>
        <EmployeeForm mode="edit" employee={employee} departments={departments ?? []} designations={designations ?? []} submitting={submitting}
          onCancel={() => navigate(-1)}
          onSubmit={async (values) => {
            setSubmitting(true); setSubmitError(null);
            try { await employeeApi.update(employeeId, toPayload(values, false)); navigate('..'); }
            catch (e) { setSubmitError(toApiError(e).message); } finally { setSubmitting(false); }
          }} />
      </Paper>
    </>
  );
}
