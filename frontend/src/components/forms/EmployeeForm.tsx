import { Autocomplete, Box, Button, Grid, MenuItem, TextField } from '@mui/material';
import { ChangeEvent, FormEvent, useEffect, useRef } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Department, Employee, EmploymentStatus, EmploymentType } from '../../types';
import {
  isValidStrictDate,
  MAX_SUPPORTED_DATE,
  MIN_SUPPORTED_DATE,
  sanitizeStrictDate,
  STRICT_DATE_MESSAGE,
  todayLocalDateString,
} from '../../utils/dateValidation';

const EMPLOYMENT_TYPES: EmploymentType[] = ['FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERN', 'TEMPORARY', 'CONSULTANT'];
const EMPLOYMENT_STATUSES: EmploymentStatus[] = ['ACTIVE', 'INACTIVE', 'ON_LEAVE', 'PROBATION', 'NOTICE_PERIOD', 'TERMINATED', 'RESIGNED'];

const baseSchema = z.object({
  employeeCode: z.string().max(50).optional(),
  firstName: z.string().min(1, 'First name is required').max(100),
  lastName: z.string().min(1, 'Last name is required').max(100),
  email: z.string().min(1, 'Email is required').email('Invalid email'),
  phone: z.string().regex(/^[+0-9()\-\s]{6,30}$/, 'Invalid phone').or(z.literal('')).optional(),
  dateOfBirth: z.string().optional().superRefine((value, ctx) => {
    if (value === undefined || value === '') return;
    if (!isValidStrictDate(value)) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: STRICT_DATE_MESSAGE });
      return;
    }
    if (value > todayLocalDateString()) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: 'Date of birth cannot be in the future.' });
    }
  }),
  gender: z.string().optional(),
  address: z.string().max(500).optional(),
  joiningDate: z.string().superRefine((value, ctx) => {
    if (value === '') {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: 'Joining date is required' });
      return;
    }
    if (!isValidStrictDate(value)) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: STRICT_DATE_MESSAGE });
    }
  }),
  designation: z.string().min(1, 'Designation is required').max(100),
  departmentId: z.string().optional(),
  employmentType: z.enum(['FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERN', 'TEMPORARY', 'CONSULTANT']),
  employmentStatus: z.enum(['ACTIVE', 'INACTIVE', 'ON_LEAVE', 'PROBATION', 'NOTICE_PERIOD', 'TERMINATED', 'RESIGNED']),
  managerId: z.string().optional(),
  profileImage: z.string().max(500).optional(),
  password: z.string().min(8, 'Password must be at least 8 characters').max(100).optional(),
});

export type EmployeeFormValues = z.infer<typeof baseSchema>;

type StrictDateName = 'dateOfBirth' | 'joiningDate';
const STRICT_DATE_NAMES: readonly StrictDateName[] = ['dateOfBirth', 'joiningDate'];

interface Props {
  mode: 'create' | 'edit';
  employee?: Employee | null;
  departments: Department[];
  designations?: { id: number; name: string }[];
  submitting?: boolean;
  onSubmit: (values: EmployeeFormValues) => void | Promise<void>;
  onCancel?: () => void;
}

export function EmployeeForm({ mode, employee, departments, designations = [], submitting, onSubmit, onCancel }: Props) {
  const schema = mode === 'create'
    ? baseSchema.extend({ password: z.string().min(8, 'Password must be at least 8 characters').max(100) })
    : baseSchema.omit({ password: true });
  // zodResolver infers union; cast to keep RHF simple
  const resolver = zodResolver(schema) as never;

  const malformedDateFields = useRef<Partial<Record<StrictDateName, boolean>>>({});
  const { register, handleSubmit, reset, setError, control, formState: { errors } } = useForm<EmployeeFormValues>({
    resolver,
    defaultValues: { employmentType: 'FULL_TIME', employmentStatus: 'ACTIVE', joiningDate: todayLocalDateString(), designation: '', departmentId: '' },
  });

  useEffect(() => {
    if (employee) {
      reset({
        employeeCode: employee.employeeCode, firstName: employee.firstName, lastName: employee.lastName,
        email: employee.email, phone: employee.phone ?? '', dateOfBirth: sanitizeStrictDate(employee.dateOfBirth),
        gender: employee.gender ?? '', address: employee.address ?? '', joiningDate: sanitizeStrictDate(employee.joiningDate),
        designation: employee.designation ?? '',
        departmentId: employee.departmentId ? String(employee.departmentId) : '',
        employmentType: (employee.employmentType as EmploymentType) ?? 'FULL_TIME',
        employmentStatus: (employee.employmentStatus as EmploymentStatus) ?? 'ACTIVE',
        managerId: employee.managerId ? String(employee.managerId) : '', profileImage: employee.profileImage ?? '',
      });
      malformedDateFields.current = {};
    }
  }, [employee, reset]);

  const field = (name: keyof EmployeeFormValues, label: string, props: Record<string, unknown> = {}) => (
    <Grid item xs={12} sm={6} key={name}>
      <TextField fullWidth label={label} error={!!errors[name]}
        helperText={(errors[name]?.message as string) ?? ''} {...register(name)} {...props} />
    </Grid>
  );

  const registerStrictDate = (name: StrictDateName) => {
    const registration = register(name);
    return {
      ...registration,
      onChange: (event: ChangeEvent<HTMLInputElement>) => {
        const value = event.target.value;
        const malformed = value === ''
          ? event.target.validity.badInput
          : !isValidStrictDate(value);

        if (malformed) event.target.value = '';
        malformedDateFields.current[name] = malformed;
        return registration.onChange(event);
      },
    };
  };

  const dateField = (name: StrictDateName, label: string, max: string) => (
    <Grid item xs={12} sm={6} key={name}>
      <TextField
        fullWidth
        type="date"
        label={label}
        error={!!errors[name]}
        helperText={(errors[name]?.message as string) ?? ''}
        InputLabelProps={{ shrink: true }}
        inputProps={{
          min: MIN_SUPPORTED_DATE,
          max,
          pattern: '[0-9]{4}-[0-9]{2}-[0-9]{2}',
        }}
        {...registerStrictDate(name)}
      />
    </Grid>
  );

  const submit = handleSubmit((values) => onSubmit(values));
  const handleFormSubmit = (event: FormEvent<HTMLFormElement>) => {
    const invalidFields = STRICT_DATE_NAMES.filter((name) => {
      if (malformedDateFields.current[name]) return true;
      const input = event.currentTarget.querySelector<HTMLInputElement>(`[name="${name}"]`);
      if (!input) return false;
      if (input.validity.badInput) return true;
      return input.value !== '' && !isValidStrictDate(input.value);
    });

    if (invalidFields.length > 0) {
      event.preventDefault();
      invalidFields.forEach((name) => setError(name, { type: 'validate', message: STRICT_DATE_MESSAGE }));
      return;
    }
    return submit(event);
  };

  return (
    <Box component="form" onSubmit={handleFormSubmit} noValidate>
      <Grid container spacing={2}>
        {mode === 'edit' && field('employeeCode', 'Employee Code')}
        {field('firstName', 'First Name')}
        {field('lastName', 'Last Name')}
        {field('email', 'Email', { type: 'email' })}
        {field('phone', 'Phone Number')}
        {dateField('dateOfBirth', 'Date of Birth', todayLocalDateString())}
        <Grid item xs={12} sm={6}>
          <TextField fullWidth select label="Gender" error={!!errors.gender} helperText={errors.gender?.message} {...register('gender')}>
            <MenuItem value="">—</MenuItem><MenuItem value="MALE">Male</MenuItem><MenuItem value="FEMALE">Female</MenuItem>
            <MenuItem value="NON_BINARY">Non-binary</MenuItem><MenuItem value="PREFER_NOT_TO_SAY">Prefer not to say</MenuItem><MenuItem value="OTHER">Other</MenuItem>
          </TextField>
        </Grid>
        <Grid item xs={12}><TextField fullWidth label="Address" multiline minRows={2} error={!!errors.address} helperText={errors.address?.message} {...register('address')} /></Grid>
        {dateField('joiningDate', 'Joining Date', MAX_SUPPORTED_DATE)}
        <Grid item xs={12} sm={6}>
          <Controller
            name="designation"
            control={control}
            render={({ field: f }) => (
              <Autocomplete
                options={designations.map((d) => d.name)}
                value={f.value || null}
                onChange={(_, value) => f.onChange(value ?? '')}
                onBlur={f.onBlur}
                isOptionEqualToValue={(option, value) => option === value}
                renderInput={(params) => (
                  <TextField
                    {...params}
                    label="Designation"
                    placeholder="Select a designation"
                    error={!!errors.designation}
                    helperText={(errors.designation?.message as string) ?? ''}
                    inputRef={f.ref}
                  />
                )}
              />
            )}
          />
        </Grid>
        <Grid item xs={12} sm={6}>
          <Controller
            name="departmentId"
            control={control}
            render={({ field: f }) => {
              const selected = departments.find((d) => String(d.id) === f.value) ?? null;
              return (
                <Autocomplete
                  options={departments}
                  value={selected}
                  onChange={(_, value) => f.onChange(value ? String(value.id) : '')}
                  onBlur={f.onBlur}
                  getOptionLabel={(option) => option.name}
                  isOptionEqualToValue={(option, value) => option.id === value.id}
                  renderInput={(params) => (
                    <TextField
                      {...params}
                      label="Department"
                      placeholder="Select a department"
                      error={!!errors.departmentId}
                      helperText={(errors.departmentId?.message as string) ?? ''}
                      inputRef={f.ref}
                    />
                  )}
                />
              );
            }}
          />
        </Grid>
        <Grid item xs={12} sm={6}>
          <TextField fullWidth select label="Employment Type" error={!!errors.employmentType} helperText={errors.employmentType?.message} {...register('employmentType')}>
            {EMPLOYMENT_TYPES.map((t) => <MenuItem key={t} value={t}>{t.replace(/_/g, ' ')}</MenuItem>)}
          </TextField>
        </Grid>
        <Grid item xs={12} sm={6}>
          <TextField fullWidth select label="Employment Status" error={!!errors.employmentStatus} helperText={errors.employmentStatus?.message} {...register('employmentStatus')}>
            {EMPLOYMENT_STATUSES.map((s) => <MenuItem key={s} value={s}>{s.replace(/_/g, ' ')}</MenuItem>)}
          </TextField>
        </Grid>
        {field('managerId', 'Manager ID (optional)', { type: 'number' })}
        {field('profileImage', 'Profile Image URL / path')}
        {mode === 'create' && (
          <Grid item xs={12} sm={6}>
            <TextField fullWidth label="Initial Password" type="password" required error={!!errors.password}
              helperText={(errors.password?.message as string) ?? 'Minimum 8 characters'} {...register('password')} />
          </Grid>
        )}
        <Grid item xs={12}>
          <Box sx={{ display: 'flex', gap: 1, justifyContent: 'flex-end' }}>
            {onCancel && <Button onClick={onCancel}>Cancel</Button>}
            <Button type="submit" variant="contained" disabled={submitting}>{submitting ? 'Saving…' : mode === 'create' ? 'Add Employee' : 'Save Changes'}</Button>
          </Box>
        </Grid>
      </Grid>
    </Box>
  );
}
