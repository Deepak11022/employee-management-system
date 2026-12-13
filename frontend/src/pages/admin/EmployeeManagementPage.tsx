import { Button, Chip, InputAdornment, MenuItem, Paper, TextField } from '@mui/material';
import SearchIcon from '@mui/icons-material/Search';
import AddIcon from '@mui/icons-material/Add';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ConfirmDialog } from '../../components/feedback/ConfirmDialog';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { employeeApi } from '../../api/employeeApi';
import { departmentApi } from '../../api/departmentApi';
import { useAsync } from '../../hooks/useAsync';
import { Employee, EmploymentStatus } from '../../types';
import { fmtDate, titleCase } from '../../utils/format';
import { toApiError } from '../../api/client';

export function EmployeeManagementPage({ basePath = '/admin', canEdit = true, canAdd = true }: { basePath?: string; canEdit?: boolean; canAdd?: boolean }) {
  const [search, setSearch] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [departmentId, setDepartmentId] = useState<number | null>(null);
  const [employmentStatus, setEmploymentStatus] = useState<EmploymentStatus | null>(null);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [sort, setSort] = useState('id');
  const [actionError, setActionError] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState<Employee | null>(null);

  const { data: departments } = useAsync(() => departmentApi.list().catch(() => []), []);
  const { data, loading, error, reload } = useAsync(
    () => employeeApi.list({ search: appliedSearch, departmentId, employmentStatus, page, size: pageSize, sort, direction: 'asc' }),
    [appliedSearch, departmentId, employmentStatus, page, pageSize, sort]);

  const columns: Column<Employee>[] = [
    { key: 'employeeCode', label: 'Code' },
    { key: 'name', label: 'Name', render: (e) => `${e.firstName} ${e.lastName}` },
    { key: 'email', label: 'Email' },
    { key: 'department', label: 'Department', render: (e) => e.departmentName ?? '—' },
    { key: 'designation', label: 'Designation' },
    { key: 'employmentStatus', label: 'Status', render: (e) => <Chip size="small" label={titleCase(e.employmentStatus)} color={e.employmentStatus === 'ACTIVE' ? 'success' : 'default'} /> },
    { key: 'joiningDate', label: 'Joined', render: (e) => fmtDate(e.joiningDate) },
  ];
  if (canEdit) columns.push({
    key: 'actions', label: 'Actions', render: (e) => (
      <span onClick={(ev) => ev.stopPropagation()} style={{ display: 'flex', gap: 8 }}>
        <Button size="small" component={Link} to={`${basePath}/employees/${e.id}`}>View</Button>
        <Button size="small" component={Link} to={`${basePath}/employees/${e.id}/edit`}>Edit</Button>
        <Button size="small" color="error" onClick={() => setConfirmDelete(e)}>Delete</Button>
      </span>
    ),
  });

  return (
    <>
      <PageHeader title="Employee Management" subtitle="Search, filter, paginate, sort, and manage employees"
        actions={canAdd ? <Button variant="contained" startIcon={<AddIcon />} component={Link} to={`${basePath}/employees/add`}>Add Employee</Button> : undefined} />
      {(error || actionError) && <ErrorAlert message={error ?? actionError ?? ''} />}
      <Paper elevation={0} sx={{ p: 2, mb: 2, border: '1px solid', borderColor: 'divider' }}>
        <form onSubmit={(ev) => { ev.preventDefault(); setAppliedSearch(search); setPage(0); }} style={{ display: 'flex', flexWrap: 'wrap', gap: 12 }}>
          <TextField size="small" label="Search name, email, code, designation" value={search} onChange={(e) => setSearch(e.target.value)}
            InputProps={{ startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" /></InputAdornment> }} sx={{ flexGrow: 1, minWidth: 220 }} />
          <Button type="submit" variant="outlined">Search</Button>
          <TextField size="small" select label="Department" value={departmentId ?? ''} onChange={(e) => { setDepartmentId(e.target.value ? Number(e.target.value) : null); setPage(0); }} sx={{ minWidth: 160 }}>
            <MenuItem value="">All departments</MenuItem>
            {(departments ?? []).map((d) => <MenuItem key={d.id} value={d.id}>{d.name}</MenuItem>)}
          </TextField>
          <TextField size="small" select label="Status" value={employmentStatus ?? ''} onChange={(e) => { setEmploymentStatus((e.target.value || null) as EmploymentStatus | null); setPage(0); }} sx={{ minWidth: 150 }}>
            <MenuItem value="">All statuses</MenuItem>
            {['ACTIVE', 'INACTIVE', 'ON_LEAVE', 'PROBATION', 'NOTICE_PERIOD', 'TERMINATED', 'RESIGNED'].map((s) => <MenuItem key={s} value={s}>{titleCase(s)}</MenuItem>)}
          </TextField>
          <TextField size="small" select label="Sort by" value={sort} onChange={(e) => setSort(e.target.value)} sx={{ minWidth: 140 }}>
            {['id', 'employeeCode', 'firstName', 'lastName', 'email', 'joiningDate', 'designation', 'employmentStatus', 'createdAt'].map((s) => <MenuItem key={s} value={s}>{titleCase(s)}</MenuItem>)}
          </TextField>
        </form>
      </Paper>
      <DataTable columns={columns} rows={data?.content ?? []} loading={loading} keyOf={(e) => e.id} emptyTitle="No employees found"
        emptyMessage="Adjust filters or add a new employee." total={data?.totalElements ?? 0} page={page} pageSize={pageSize}
        onPageChange={setPage} onPageSizeChange={(s) => { setPageSize(s); setPage(0); }} />
      <ConfirmDialog open={!!confirmDelete} title="Deactivate employee?" danger confirmLabel="Deactivate"
        message={confirmDelete ? `Soft-delete / deactivate ${confirmDelete.firstName} ${confirmDelete.lastName}? Historical attendance and leave records are retained.` : ''}
        onCancel={() => setConfirmDelete(null)}
        onConfirm={async () => {
          if (!confirmDelete) return;
          try { await employeeApi.remove(confirmDelete.id); await reload(); }
          catch (e) { setActionError(toApiError(e).message); } finally { setConfirmDelete(null); }
        }} />
    </>
  );
}
