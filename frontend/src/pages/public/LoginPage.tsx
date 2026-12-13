import { Alert, Box, Button, Checkbox, Container, FormControlLabel, Paper, TextField, Typography } from '@mui/material';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { toApiError } from '../../api/client';

const schema = z.object({
  email: z.string().min(1, 'Email is required').email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required'),
});

type FormValues = z.infer<typeof schema>;

export function LoginPage() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const params = new URLSearchParams(location.search);
  const sessionExpired = params.get('sessionExpired') === 'true';
  const redirect = params.get('redirect');
  const registrationSuccess = Boolean(
    (location.state as { registrationSuccess?: boolean } | null)?.registrationSuccess);

  const { register, handleSubmit, formState: { errors } } = useForm<FormValues>({ resolver: zodResolver(schema) });

  if (user) return <Navigate to="/" replace />;

  async function onSubmit(values: FormValues) {
    setSubmitting(true); setError(null);
    try {
      const me = await login(values.email, values.password);
      const home = me.role === 'ADMIN' ? '/admin/dashboard' : me.role === 'HR' ? '/hr/dashboard' : '/employee/dashboard';
      navigate(redirect && redirect.startsWith('/') ? redirect : home, { replace: true });
    } catch (err) { setError(toApiError(err).message); } finally { setSubmitting(false); }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', bgcolor: '#0d47a1', p: 2,
      background: 'linear-gradient(135deg,#0d47a1 0%,#1565c0 50%,#42a5f5 100%)' }}>
      <Container maxWidth="xs">
        <Paper elevation={4} sx={{ p: { xs: 3, sm: 4 }, borderRadius: 3 }}>
          <Box sx={{ textAlign: 'center', mb: 3 }}>
            <Box sx={{ width: 56, height: 56, borderRadius: 2, bgcolor: 'primary.main', color: '#fff', mx: 'auto', mb: 2,
              display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 26, fontWeight: 700 }}>E</Box>
            <Typography variant="h5" fontWeight={700}>Employee Management</Typography>
            <Typography color="text.secondary" variant="body2">Sign in to your account</Typography>
          </Box>
          {sessionExpired && <Alert severity="warning" sx={{ mb: 2 }}>Your session expired. Please sign in again.</Alert>}
          {registrationSuccess && <Alert severity="success" sx={{ mb: 2 }}>Registration successful. You can now sign in.</Alert>}
          {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
          <Box component="form" onSubmit={handleSubmit(onSubmit)} noValidate>
            <TextField label="Email" type="email" fullWidth margin="normal" autoComplete="email"
              error={!!errors.email} helperText={errors.email?.message} {...register('email')} />
            <TextField label="Password" type="password" fullWidth margin="normal" autoComplete="current-password"
              error={!!errors.password} helperText={errors.password?.message} {...register('password')} />
            <FormControlLabel control={<Checkbox size="small" />} label="Remember me" sx={{ mt: 1 }} />
            <Button type="submit" variant="contained" fullWidth size="large" disabled={submitting} sx={{ mt: 2 }}>
              {submitting ? 'Signing in…' : 'Sign in'}
            </Button>
            <Button type="button" fullWidth size="small" sx={{ mt: 1 }} onClick={() => navigate('/register')}>
              Don't have an account? Register here
            </Button>
            <Button type="button" fullWidth size="small" sx={{ mt: 1 }} onClick={() => navigate('/signup')}>
              Create employee account
            </Button>
          </Box>
        </Paper>
      </Container>
    </Box>
  );
}
