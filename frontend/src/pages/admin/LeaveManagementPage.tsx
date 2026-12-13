import { Button, Chip, Grid, MenuItem, Paper, TextField } from '@mui/material';
import { useState } from 'react';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { leaveApi } from '../../api/leaveApi';
import { LeaveRequest, LeaveStatus } from '../../types';
import { fmtDate, titleCase } from '../../utils/format';
import { toApiError } from '../../api/client';

export function LeaveManagementPage({ approvalOnly = false, baseTitle = 'Leave Management' }: { approvalOnly?: boolean; baseTitle?: string }) {
  const [status, setStatus] = useState<LeaveStatus | null>(approvalOnly ? 'PENDING' : null);
  const [remarks, setRemarks] = useState<Record<number, string>>({});
  const [actionError, setActionError] = useState<string | null>(null);

  const { data, loading, error, reload } = useAsync(() => leaveApi.list({ status: status ?? undefined, size: 100 }), [status]);

  const columns: Column<LeaveRequest>[] = [
    { key: 'employee', label: 'Employee', render: (l) => `${l.employeeName} (${l.employeeCode})` },
    { key: 'department', label: 'Department', render: (l) => l.departmentName ?? '—' },
    { key: 'leaveTypeName', label: 'Type', render: (l) => l.leaveTypeName },
    { key: 'startDate', label: 'From', render: (l) => fmtDate(l.startDate) },
    { key: 'endDate', label: 'To', render: (l) => fmtDate(l.endDate) },
    { key: 'numberOfDays', label: 'Days', render: (l) => l.numberOfDays },
    { key: 'reason', label: 'Reason', render: (l) => l.reason ?? '—' },
    { key: 'status', label: 'Status', render: (l) => <Chip size="small" label={titleCase(l.status)} /> },
  ];

  const actionsColumn: Column<LeaveRequest> = { key: 'actions', label: 'Actions', render: (l) => l.status === 'PENDING' ? (
    <span style={{ display: 'flex', flexDirection: 'column', gap: 4, minWidth: 180 }}>
      <TextField size="small" placeholder="Remarks" value={remarks[l.id] ?? ''} onChange={(e) => setRemarks({ ...remarks, [l.id]: e.target.value })} />
      <span style={{ display: 'flex', gap: 8 }}>
        <Button size="small" color="success" variant="contained" onClick={async () => { try { await leaveApi.approve(l.id, remarks[l.id]); await reload(); } catch (e) { setActionError(toApiError(e).message); } }}>Approve</Button>
        <Button size="small" color="error" variant="outlined" onClick={async () => { try { await leaveApi.reject(l.id, remarks[l.id]); await reload(); } catch (e) { setActionError(toApiError(e).message); } }}>Reject</Button>
      </span>
    </span>
  ) : (l.approvalRemarks ?? '—') };
  const tableColumns = approvalOnly ? [...columns, actionsColumn] : [...columns, { ...actionsColumn, render: (l: LeaveRequest) => l.status === 'PENDING' ? actionsColumn.render?.(l) : (l.approvalRemarks ?? '—') } as Column<LeaveRequest>];

  return (
    <>
      <PageHeader title={baseTitle} subtitle="Apply, review, approve, reject, cancel leave; balances & reports" />
      {(error || actionError) && <ErrorAlert message={error ?? actionError ?? ''} />}
      <Paper elevation={0} sx={{ p: 2, mb: 2, border: '1px solid', borderColor: 'divider' }}>
        <Grid container spacing={1.5}>
          <Grid item xs={12} sm={4}><TextField fullWidth size="small" select label="Status filter" value={status ?? ''} onChange={(e) => setStatus((e.target.value || null) as LeaveStatus | null)}>
            <MenuItem value="">All statuses</MenuItem>{['PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'].map((s) => <MenuItem key={s} value={s}>{titleCase(s)}</MenuItem>)}
          </TextField></Grid>
        </Grid>
      </Paper>
      <DataTable columns={tableColumns} rows={data?.content ?? []} loading={loading} keyOf={(l) => l.id} emptyTitle="No leave requests" />
    </>
  );
}
