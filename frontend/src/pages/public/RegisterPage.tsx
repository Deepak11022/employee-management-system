import { Alert, Box, Button, Container, IconButton, InputAdornment, Paper, TextField, Typography } from '@mui/material';
import VisibilityIcon from '@mui/icons-material/Visibility';
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Navigate, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { toApiError } from '../../api/client';
import { authApi } from '../../api/authApi';

const PASSWORD_RULES = 'At least 8 characters, with uppercase, lowercase, number, and special character.';

const schema = z.object({
  firstName: z.string().min(1, 'First name is required').max(100, 'First name must be at most 100 characters'),
  lastName: z.string().min(1, 'Last name is required').max(100, 'Last name must be at most 100 characters'),
  email: z.string().min(1, 'Email is required').email('Enter a valid email address').max(255),
  phoneNumber: z.string().min(1, 'Phone number is required')
    .regex(/^[+0-9()\-\s]{6,30}$/, 'Phone number is invalid'),
  password: z.string()
    .min(1, 'Password is required')
    .min(8, 'Password must be at least 8 characters')
    .max(100, 'Password must be at most 100 characters')
    .regex(/[a-z]/, 'Password needs a lowercase letter')
    .regex(/[A-Z]/, 'Password needs an uppercase letter')
    .regex(/\d/, 'Password needs a number')
    .regex(/[^A-Za-z0-9]/, 'Password needs a special character'),
  confirmPassword: z.string().min(1, 'Confirm password is required'),
  setupToken: z.string().min(1, 'Setup token is required'),
}).refine((v) => v.password === v.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match' });

type FormValues = z.infer<typeof schema>;

export function RegisterPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  const { register, handleSubmit, formState: { errors } } = useForm<FormValues>({ resolver: zodResolver(schema) });

  if (user) return <Navigate to="/" replace />;

  async function onSubmit(values: FormValues) {
    setSubmitting(true); setError(null);
    try {
      await authApi.register({
        firstName: values.firstName,
        lastName: values.lastName,
        email: values.email,
        phoneNumber: values.phoneNumber,
        password: values.password,
        confirmPassword: values.confirmPassword,
        setupToken: values.setupToken,
        // No role; server assigns ADMIN only in protected initial/admin-authorized workflows.
      });
      navigate('/login', { replace: true, state: { registrationSuccess: true } });   // back to sign in + success
    } catch (err) { setError(toApiError(err).message); } finally { setSubmitting(false); }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center', bgcolor: '#0d47a1', p: 2,
      background: 'linear-gradient(135deg,#0d47a1 0%,#1565c0 50%,#42a5f5 100%)' }}>
      <Container maxWidth="sm">
        <Paper elevation={4} sx={{ p: { xs: 3, sm: 4 }, borderRadius: 3, width: '100%' }}>
          <Box sx={{ textAlign: 'center', mb: 3 }}>
            <Box sx={{ width: 56, height: 56, borderRadius: 2, bgcolor: 'primary.main', color: '#fff', mx: 'auto', mb: 2,
              display: 'flex', alignItems: 'center', justifyContent: 'center', fontSize: 26, fontWeight: 700 }}>E</Box>
            <Typography variant="h5" fontWeight={700}>Employee Management</Typography>
            <Typography color="text.secondary" variant="body2">Register administrator</Typography>
          </Box>

          {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

          <Box component="form" onSubmit={handleSubmit(onSubmit)} noValidate>
            <TextField label="First Name" fullWidth margin="normal" autoComplete="given-name"
              error={!!errors.firstName} helperText={errors.firstName?.message} {...register('firstName')} />
            <TextField label="Last Name" fullWidth margin="normal" autoComplete="family-name"
              error={!!errors.lastName} helperText={errors.lastName?.message} {...register('lastName')} />
            <TextField label="Email" type="email" fullWidth margin="normal" autoComplete="email"
              error={!!errors.email} helperText={errors.email?.message} {...register('email')} />
            <TextField label="Phone Number" type="tel" fullWidth margin="normal" autoComplete="tel"
              error={!!errors.phoneNumber} helperText={errors.phoneNumber?.message} {...register('phoneNumber')} />

            <TextField label="Password" type={showPassword ? 'text' : 'password'} fullWidth margin="normal" autoComplete="new-password"
              error={!!errors.password} helperText={errors.password?.message ?? PASSWORD_RULES} {...register('password')}
              InputProps={{ endAdornment: (
                <InputAdornment position="end">
                  <IconButton aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword((v) => !v)} edge="end">
                    {showPassword ? <VisibilityOffIcon /> : <VisibilityIcon />}
                  </IconButton>
                </InputAdornment>) }} />
            <TextField label="Confirm Password" type={showConfirmPassword ? 'text' : 'password'} fullWidth margin="normal" autoComplete="new-password"
              error={!!errors.confirmPassword} helperText={errors.confirmPassword?.message} {...register('confirmPassword')}
              InputProps={{ endAdornment: (
                <InputAdornment position="end">
                  <IconButton aria-label={showConfirmPassword ? 'Hide confirm password' : 'Show confirm password'} onClick={() => setShowConfirmPassword((v) => !v)} edge="end">
                    {showConfirmPassword ? <VisibilityOffIcon /> : <VisibilityIcon />}
                  </IconButton>
                </InputAdornment>) }} />

            <TextField label="One-time Setup Token" type="password" fullWidth margin="normal" autoComplete="off"
              error={!!errors.setupToken} helperText={errors.setupToken?.message ?? 'Configured securely on the server; never share it.'}
              {...register('setupToken')} />

            <Button type="submit" variant="contained" fullWidth size="large" disabled={submitting} sx={{ mt: 2 }}>
              {submitting ? 'Registering…' : 'Register'}
            </Button>
          </Box>
        </Paper>
      </Container>
    </Box>
  );
}
