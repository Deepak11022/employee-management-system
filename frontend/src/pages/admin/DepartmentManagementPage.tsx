import { Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Grid, MenuItem, Paper, TextField } from '@mui/material';
import AddIcon from '@mui/icons-material/Add';
import { useState } from 'react';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ConfirmDialog } from '../../components/feedback/ConfirmDialog';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { departmentApi } from '../../api/departmentApi';
import { employeeApi } from '../../api/employeeApi';
import { Department } from '../../types';
import { fmtDate } from '../../utils/format';
import { toApiError } from '../../api/client';

interface FormState { name: string; code: string; description: string; headEmployeeId: string }
const emptyForm: FormState = { name: '', code: '', description: '', headEmployeeId: '' };

export function DepartmentManagementPage() {
  const { data: departments, loading, error, reload } = useAsync(() => departmentApi.list(), []);
  const { data: employees } = useAsync(() => employeeApi.list({ size: 100 }).then((p) => p.content).catch(() => []), []);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<Department | null>(null);
  const [form, setForm] = useState<FormState>(emptyForm);
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState<Department | null>(null);

  function openCreate() { setEditing(null); setForm(emptyForm); setFormError(null); setDialogOpen(true); }
  function openEdit(d: Department) {
    setEditing(d); setForm({ name: d.name, code: d.code, description: d.description ?? '', headEmployeeId: d.headEmployeeId ? String(d.headEmployeeId) : '' });
    setFormError(null); setDialogOpen(true);
  }
  async function save() {
    setSaving(true); setFormError(null);
    try {
      const payload = { name: form.name, code: form.code, description: form.description || undefined, headEmployeeId: form.headEmployeeId ? Number(form.headEmployeeId) : null };
      if (editing) await departmentApi.update(editing.id, payload); else await departmentApi.create(payload);
      setDialogOpen(false); await reload();
    } catch (e) { setFormError(toApiError(e).message); } finally { setSaving(false); }
  }

  const columns: Column<Department>[] = [
    { key: 'name', label: 'Department' }, { key: 'code', label: 'Code' },
    { key: 'description', label: 'Description', render: (d) => d.description ?? '—' },
    { key: 'head', label: 'Head', render: (d) => d.headEmployeeName ?? '—' },
    { key: 'employeeCount', label: 'Employees', render: (d) => <Chip size="small" label={d.employeeCount} /> },
    { key: 'activeEmployeeCount', label: 'Active', render: (d) => d.activeEmployeeCount },
    { key: 'createdAt', label: 'Created', render: (d) => fmtDate(d.createdAt) },
    { key: 'actions', label: 'Actions', render: (d) => (
      <span style={{ display: 'flex', gap: 8 }}>
        <Button size="small" onClick={() => openEdit(d)}>Edit</Button>
        <Button size="small" color="error" onClick={() => setConfirmDelete(d)}>Delete</Button>
      </span>) },
  ];

  return (
    <>
      <PageHeader title="Department Management" subtitle="Departments, heads, members, statistics" actions={<Button variant="contained" startIcon={<AddIcon />} onClick={openCreate}>Add Department</Button>} />
      {(error || formError) && <ErrorAlert message={error ?? formError ?? ''} />}
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
        <DataTable columns={columns} rows={departments ?? []} loading={loading} keyOf={(d) => d.id} emptyTitle="No departments" />
      </Paper>

      <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editing ? 'Edit Department' : 'Create Department'}</DialogTitle>
        <DialogContent>
          {formError && <ErrorAlert message={formError} />}
          <Grid container spacing={2} sx={{ mt: 0.5 }}>
            <Grid item xs={12} sm={6}><TextField fullWidth label="Department Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Grid>
            <Grid item xs={12} sm={6}><TextField fullWidth label="Department Code" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} /></Grid>
            <Grid item xs={12}><TextField fullWidth multiline minRows={2} label="Description" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></Grid>
            <Grid item xs={12}>
              <TextField fullWidth select label="Department Head" value={form.headEmployeeId} onChange={(e) => setForm({ ...form, headEmployeeId: e.target.value })}>
                <MenuItem value="">— None —</MenuItem>
                {(employees ?? []).map((e) => <MenuItem key={e.id} value={String(e.id)}>{e.firstName} {e.lastName} ({e.employeeCode})</MenuItem>)}
              </TextField>
            </Grid>
          </Grid>
        </DialogContent>
        <DialogActions><Button onClick={() => setDialogOpen(false)}>Cancel</Button><Button variant="contained" disabled={saving} onClick={save}>{saving ? 'Saving…' : 'Save'}</Button></DialogActions>
      </Dialog>

      <ConfirmDialog open={!!confirmDelete} title="Delete department?" danger confirmLabel="Delete"
        message={confirmDelete ? `Delete "${confirmDelete.name}"? Blocked if active employees are assigned unless they are reassigned first.` : ''}
        onCancel={() => setConfirmDelete(null)}
        onConfirm={async () => {
          if (!confirmDelete) return;
          try { await departmentApi.remove(confirmDelete.id); await reload(); }
          catch (e) { setFormError(toApiError(e).message); } finally { setConfirmDelete(null); }
        }} />
      <Box />
    </>
  );
}
