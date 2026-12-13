import { Button, Chip, Grid, Paper } from '@mui/material';
import { Link } from 'react-router-dom';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { DataTable, Column } from '../../components/tables/DataTable';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { leaveApi } from '../../api/leaveApi';
import { LeaveBalance, LeaveRequest } from '../../types';
import { fmtDate, titleCase } from '../../utils/format';

export function MyLeavesPage() {
  const { data: leaves, loading, error, reload } = useAsync(() => leaveApi.my(), []);
  const { data: balance } = useAsync(() => leaveApi.balance(), []);

  const columns: Column<LeaveRequest>[] = [
    { key: 'leaveTypeName', label: 'Type' }, { key: 'startDate', label: 'From', render: (l) => fmtDate(l.startDate) },
    { key: 'endDate', label: 'To', render: (l) => fmtDate(l.endDate) }, { key: 'numberOfDays', label: 'Days' },
    { key: 'reason', label: 'Reason', render: (l) => l.reason ?? '—' },
    { key: 'status', label: 'Status', render: (l) => <Chip size="small" label={titleCase(l.status)} /> },
    { key: 'approvalRemarks', label: 'Remarks', render: (l) => l.approvalRemarks ?? '—' },
    { key: 'actions', label: '', render: (l) => l.status === 'PENDING' ? <Button size="small" color="error" onClick={async () => { await leaveApi.cancel(l.id); await reload(); }}>Cancel</Button> : null },
  ];
  const balanceColumns: Column<LeaveBalance>[] = [
    { key: 'leaveTypeName', label: 'Type' }, { key: 'annualQuota', label: 'Quota', render: (b) => b.annualQuota ?? (b.unlimited ? 'Unlimited' : '—') },
    { key: 'usedDays', label: 'Used', render: (b) => b.usedDays }, { key: 'pendingDays', label: 'Pending', render: (b) => b.pendingDays },
    { key: 'availableDays', label: 'Available', render: (b) => b.unlimited ? 'Unlimited' : (b.availableDays ?? '—') },
  ];
  return (
    <>
      <PageHeader title="My Leaves" subtitle="Leave history, balance, request status" actions={<Button variant="contained" component={Link} to="/employee/apply-leave">Apply Leave</Button>} />
      {error && <ErrorAlert message={error} />}
      <Grid container spacing={2}>
        <Grid item xs={12} md={5}><Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
          <DataTable columns={balanceColumns} rows={balance ?? []} keyOf={(b) => b.leaveTypeId} emptyTitle="No leave types" /></Paper></Grid>
        <Grid item xs={12} md={7}><Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
          <DataTable columns={columns} rows={leaves ?? []} loading={loading} keyOf={(l) => l.id} emptyTitle="No leave requests" /></Paper></Grid>
      </Grid>
    </>
  );
}
