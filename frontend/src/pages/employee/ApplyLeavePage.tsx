import { Box, Button, Grid, MenuItem, Paper, TextField } from '@mui/material';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { leaveApi } from '../../api/leaveApi';
import { toApiError } from '../../api/client';

const schema = z.object({
  leaveTypeId: z.string().min(1, 'Leave type is required'),
  startDate: z.string().min(1, 'Start date is required'),
  endDate: z.string().min(1, 'End date is required'),
  reason: z.string().max(1000, 'Reason is too long').optional(),
}).refine((v) => !v.startDate || !v.endDate || v.startDate <= v.endDate, {
  message: 'Start date cannot be after end date', path: ['endDate'],
});

type Values = z.infer<typeof schema>;

export function ApplyLeavePage() {
  const navigate = useNavigate();
  const { data: types } = useAsync(() => leaveApi.types(), []);
  const [error, setError] = useState<string | null>(null); const [submitting, setSubmitting] = useState(false);
  const { register, handleSubmit, watch, formState: { errors } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { leaveTypeId: '', startDate: '', endDate: '', reason: '' },
  });
  const start = watch('startDate'); const end = watch('endDate');
  const days = start && end && start <= end ? Math.round((Date.parse(end) - Date.parse(start)) / 86400000) + 1 : 0;

  async function onSubmit(values: Values) {
    setSubmitting(true); setError(null);
    try {
      await leaveApi.apply({ leaveTypeId: Number(values.leaveTypeId), startDate: values.startDate, endDate: values.endDate, reason: values.reason });
      navigate('/employee/leaves');
    } catch (e) { setError(toApiError(e).message); } finally { setSubmitting(false); }
  }

  return (
    <>
      <PageHeader title="Apply Leave" subtitle="Submit a leave request for approval" />
      {error && <ErrorAlert message={error} />}
      <Paper elevation={0} sx={{ p: 3, border: '1px solid', borderColor: 'divider', maxWidth: 720 }}>
        <Box component="form" onSubmit={handleSubmit(onSubmit)} noValidate>
          <Grid container spacing={2}>
            <Grid item xs={12}><TextField fullWidth select label="Leave Type" error={!!errors.leaveTypeId} helperText={errors.leaveTypeId?.message}
                value={watch('leaveTypeId') || ''} {...register('leaveTypeId')}>
              <MenuItem value="">Select…</MenuItem>{(types ?? []).map((t) => <MenuItem key={t.id} value={String(t.id)}>{t.name}</MenuItem>)}
            </TextField></Grid>
            <Grid item xs={12} sm={6}><TextField fullWidth type="date" label="Start Date" error={!!errors.startDate} helperText={errors.startDate?.message} InputLabelProps={{ shrink: true }} {...register('startDate')} /></Grid>
            <Grid item xs={12} sm={6}><TextField fullWidth type="date" label="End Date" error={!!errors.endDate} helperText={errors.endDate?.message} InputLabelProps={{ shrink: true }} {...register('endDate')} /></Grid>
            <Grid item xs={12}><TextField fullWidth multiline minRows={3} label="Reason" error={!!errors.reason} helperText={errors.reason?.message} {...register('reason')} /></Grid>
            <Grid item xs={12}>
              <TextField fullWidth size="small" label="Number of Days" value={days} InputProps={{ readOnly: true }} />
            </Grid>
            <Grid item xs={12} sx={{ display: 'flex', justifyContent: 'flex-end', gap: 1 }}><Button onClick={() => navigate(-1)}>Cancel</Button><Button type="submit" variant="contained" disabled={submitting}>{submitting ? 'Submitting…' : 'Submit Request'}</Button></Grid>
          </Grid>
        </Box>
      </Paper>
    </>
  );
}
