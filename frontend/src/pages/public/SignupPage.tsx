import { Alert, Autocomplete, Box, Button, Container, MenuItem, Paper, TextField, Typography } from '@mui/material';
import { useEffect, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Navigate, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { toApiError } from '../../api/client';
import { authApi } from '../../api/authApi';
import { designationApi } from '../../api/designationApi';

const EMPLOYMENT_TYPES = ['FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERN', 'TEMPORARY', 'CONSULTANT'] as const;

const schema = z.object({
  firstName: z.string().min(1, 'First name is required').max(100),
  lastName: z.string().min(1, 'Last name is required').max(100),
  email: z.string().min(1, 'Email is required').email('Enter a valid email address').max(255),
  password: z.string().min(8, 'Password must be at least 8 characters').max(100),
  confirmPassword: z.string().min(1, 'Please confirm your password'),
  designation: z.string().min(1, 'Designation is required').max(100),
  joiningDate: z.string().min(1, 'Joining date is required'),
  employmentType: z.enum(EMPLOYMENT_TYPES),
}).refine((v) => v.password === v.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match' });

type FormValues = z.infer<typeof schema>;

function todayLocalDateString(): string {
  const d = new Date();
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
}

export function SignupPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const [submitted, setSubmitted] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [designations, setDesignations] = useState<string[]>([]);

  const { register, handleSubmit, control, formState: { errors } } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      firstName: '', lastName: '', email: '', password: '', confirmPassword: '',
      designation: '', joiningDate: todayLocalDateString(), employmentType: 'FULL_TIME',
    },
  });

  useEffect(() => {
    designationApi.list().then((items) => setDesignations(items.map((d) => d.name))).catch(() => setDesignations([]));
  }, []);

  if (user) return <Navigate to="/" replace />;

  async function onSubmit(values: FormValues) {
    setSubmitting(true); setError(null);
    try {
      await authApi.signup({
        firstName: values.firstName,
        lastName: values.lastName,
        email: values.email,
        password: values.password,   // never echoed back / stored in component output
        designation: values.designation,
        joiningDate: values.joiningDate,
        employmentType: values.employmentType,
      });
      setSubmitted(true);
    } catch (err) { setError(toApiError(err).message); } finally { setSubmitting(false); }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', bgcolor: '#0d47a1', p: 2,
      background: 'linear-gradient(135deg,#0d47a1 0%,#1565c0 50%,#42a5f5 100%)' }}>
      <Container maxWidth="sm">
        <Paper elevation={4} sx={{ p: { xs: 3, sm: 4 }, borderRadius: 3 }}>
          <Box sx={{ textAlign: 'center', mb: 3 }}>
            <Typography variant="h5" fontWeight={700}>Create employee account</Typography>
            <Typography color="text.secondary" variant="body2">Register as an employee; HR/admin can assign organizational details</Typography>
          </Box>

          {submitted ? (
            <>
              <Alert severity="success" sx={{ mb: 2 }}>Account created. You can now sign in.</Alert>
              <Button type="button" variant="contained" fullWidth onClick={() => navigate('/login')}>Go to sign in</Button>
            </>
          ) : (
            <>
              {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
              <Box component="form" onSubmit={handleSubmit(onSubmit)} noValidate>
                <TextField label="First name" fullWidth margin="normal" autoComplete="given-name"
                  error={!!errors.firstName} helperText={errors.firstName?.message} {...register('firstName')} />
                <TextField label="Last name" fullWidth margin="normal" autoComplete="family-name"
                  error={!!errors.lastName} helperText={errors.lastName?.message} {...register('lastName')} />
                <TextField label="Email" type="email" fullWidth margin="normal" autoComplete="email"
                  error={!!errors.email} helperText={errors.email?.message} {...register('email')} />
                <TextField label="Password" type="password" fullWidth margin="normal" autoComplete="new-password"
                  error={!!errors.password} helperText={errors.password?.message ?? 'At least 8 characters'} {...register('password')} />
                <TextField label="Confirm password" type="password" fullWidth margin="normal" autoComplete="new-password"
                  error={!!errors.confirmPassword} helperText={errors.confirmPassword?.message} {...register('confirmPassword')} />
                <Controller
                  name="designation"
                  control={control}
                  render={({ field }) => (
                    <Autocomplete
                      options={designations}
                      value={field.value || null}
                      onChange={(_, value) => field.onChange(value ?? '')}
                      onBlur={field.onBlur}
                      renderInput={(params) => (
                        <TextField
                          {...params}
                          label="Designation"
                          placeholder="Select a designation"
                          margin="normal"
                          error={!!errors.designation}
                          helperText={errors.designation?.message}
                          inputRef={field.ref}
                        />
                      )}
                    />
                  )}
                />
                <TextField label="Joining date" type="date" fullWidth margin="normal" InputLabelProps={{ shrink: true }}
                  error={!!errors.joiningDate} helperText={errors.joiningDate?.message} {...register('joiningDate')} />
                <TextField label="Employment type" select fullWidth margin="normal"
                  error={!!errors.employmentType} helperText={errors.employmentType?.message} {...register('employmentType')}>
                  {EMPLOYMENT_TYPES.map((t) => <MenuItem key={t} value={t}>{t.replace(/_/g, ' ')}</MenuItem>)}
                </TextField>
                <Button type="submit" variant="contained" fullWidth size="large" disabled={submitting} sx={{ mt: 2 }}>
                  {submitting ? 'Creating account…' : 'Create account'}
                </Button>
              </Box>
            </>
          )}

          <Button type="button" fullWidth sx={{ mt: 1 }} onClick={() => navigate('/login')}>Already have an account? Sign in</Button>
        </Paper>
      </Container>
    </Box>
  );
}
