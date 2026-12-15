import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { vi } from 'vitest';
import { EmployeeForm } from '../components/forms/EmployeeForm';
import { Employee } from '../types';
import { fmtDate } from '../utils/format';
import {
  isValidStrictDate,
  STRICT_DATE_MESSAGE,
  todayLocalDateString,
} from '../utils/dateValidation';

function renderCreate() {
  const onSubmit = vi.fn();
  render(<EmployeeForm mode="create" departments={[]} designations={[{ id: 1, name: 'Software Developer' }]} onSubmit={onSubmit} />);
  fireEvent.change(screen.getByLabelText(/first name/i), { target: { value: 'Ada' } });
  fireEvent.change(screen.getByLabelText(/last name/i), { target: { value: 'Lovelace' } });
  fireEvent.change(screen.getByLabelText(/^email$/i), { target: { value: 'ada@example.com' } });
  const designationInput = screen.getByLabelText(/designation/i);
  fireEvent.mouseDown(designationInput);
  const option = screen.getByRole('option', { name: 'Software Developer' });
  fireEvent.click(option);
  fireEvent.change(screen.getByLabelText(/initial password/i), { target: { value: 'password123' } });
  return onSubmit;
}

function sampleEmployee(overrides: Partial<Employee> = {}): Employee {
  return {
    id: 1,
    employeeCode: 'EMP-000001',
    firstName: 'Ada',
    lastName: 'Lovelace',
    email: 'ada@example.com',
    phone: null,
    dateOfBirth: '1998-05-15',
    gender: null,
    address: null,
    joiningDate: '2024-01-05',
    designation: 'Engineer',
    departmentId: null,
    departmentName: null,
    employmentType: 'FULL_TIME',
    employmentStatus: 'ACTIVE',
    managerId: null,
    managerName: null,
    profileImage: null,
    userId: null,
    createdAt: '2024-01-05T00:00:00Z',
    updatedAt: '2024-01-05T00:00:00Z',
    ...overrides,
  };
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: /add employee/i }));
}

/** JSDOM can silently sanitize invalid native dates; inject the event value a browser would report. */
function forceDateInputValue(input: HTMLInputElement, value: string) {
  Object.defineProperty(input, 'value', { configurable: true, writable: true, value });
  fireEvent.change(input);
}

describe('strict calendar date validation', () => {
  it('renders saved strict dates without UTC/local timezone shifting', () => {
    expect(fmtDate('1998-05-15')).toBe('1998-05-15');
    expect(fmtDate('2024-01-05')).toBe('2024-01-05');
  });


  it.each(['1998-05-15', '2000-02-29', '2020-12-31', '0001-01-01', '9999-12-31'])(
    'accepts valid strict date %s',
    (value) => expect(isValidStrictDate(value)).toBe(true),
  );

  it.each([
    '275760-01-11',
    '222222-01-05',
    '10000-01-01',
    '0000-01-01',
    '2023-02-29',
    '2024-13-01',
    '2024-00-10',
    '2024-01-00',
    '2024-01-32',
    '2024-1-05',
    '2024-01-5',
    '01-05-2024',
    '2024-01-05T00:00:00',
    'malformed',
    '',
  ])('rejects invalid strict date %s', (value) => expect(isValidStrictDate(value)).toBe(false));
});

describe('employee calendar date form', () => {
  it('creates an employee with normal valid dates in strict YYYY-MM-DD form', async () => {
    const onSubmit = renderCreate();
    fireEvent.change(screen.getByLabelText(/date of birth/i), { target: { value: '1998-05-15' } });
    fireEvent.change(screen.getByLabelText(/joining date/i), { target: { value: '2024-01-05' } });
    submit();

    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1));
    expect(onSubmit.mock.calls[0][0]).toMatchObject({ dateOfBirth: '1998-05-15', joiningDate: '2024-01-05' });
  });

  it('updates an employee with valid dates without conversion or timezone shifting', async () => {
    const onSubmit = vi.fn();
    render(<EmployeeForm mode="edit" employee={sampleEmployee()} departments={[]} onSubmit={onSubmit} />);
    fireEvent.change(screen.getByLabelText(/date of birth/i), { target: { value: '2000-02-29' } });
    fireEvent.change(screen.getByLabelText(/joining date/i), { target: { value: '2020-12-31' } });
    fireEvent.click(screen.getByRole('button', { name: /save changes/i }));

    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1));
    expect(onSubmit.mock.calls[0][0]).toMatchObject({ dateOfBirth: '2000-02-29', joiningDate: '2020-12-31' });
  });

  it('rejects six-digit years in both fields and does not place them in form state or submit', async () => {
    const onSubmit = renderCreate();
    const dateOfBirth = screen.getByLabelText(/date of birth/i) as HTMLInputElement;
    const joiningDate = screen.getByLabelText(/joining date/i) as HTMLInputElement;
    fireEvent.change(dateOfBirth, { target: { value: '275760-01-11' } });
    fireEvent.change(joiningDate, { target: { value: '222222-01-05' } });
    submit();

    expect(await screen.findAllByText(STRICT_DATE_MESSAGE)).not.toHaveLength(0);
    expect(dateOfBirth.value).toBe('');
    expect(joiningDate.value).toBe('');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it.each(['275760-01-11', '222222-01-05', '2023-02-29', '2024-13-01', '2024-00-10', '01-05-2024', 'malformed'])(
    'rejects malformed or invalid joining date %s',
    async (value) => {
      const onSubmit = renderCreate();
      forceDateInputValue(screen.getByLabelText(/joining date/i) as HTMLInputElement, value);
      submit();

      expect(await screen.findByText(STRICT_DATE_MESSAGE)).toBeInTheDocument();
      expect(onSubmit).not.toHaveBeenCalled();
    },
  );

  it('rejects malformed or invalid DOB and invalid calendar dates', async () => {
    const onSubmit = renderCreate();
    forceDateInputValue(screen.getByLabelText(/date of birth/i) as HTMLInputElement, '2023-02-29');
    submit();

    expect(await screen.findByText(STRICT_DATE_MESSAGE)).toBeInTheDocument();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('requires joining date but leaves DOB optional', async () => {
    const onSubmit = renderCreate();
    fireEvent.change(screen.getByLabelText(/joining date/i), { target: { value: '' } });
    submit();
    expect(await screen.findByText('Joining date is required')).toBeInTheDocument();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('rejects future DOB but sets maximum date to today', async () => {
    const onSubmit = renderCreate();
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    const dateOfBirth = screen.getByLabelText(/date of birth/i) as HTMLInputElement;
    expect(dateOfBirth).toHaveAttribute('max', todayLocalDateString());
    expect(dateOfBirth).toHaveAttribute('min', '0001-01-01');
    fireEvent.change(dateOfBirth, { target: { value: todayLocalDateString(tomorrow) } });
    submit();

    expect(await screen.findByText('Date of birth cannot be in the future.')).toBeInTheDocument();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('accepts DOB today and joining dates at supported boundaries', async () => {
    const onSubmit = renderCreate();
    fireEvent.change(screen.getByLabelText(/date of birth/i), { target: { value: todayLocalDateString() } });
    fireEvent.change(screen.getByLabelText(/joining date/i), { target: { value: '0001-01-01' } });
    submit();
    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1));
    expect(onSubmit.mock.calls[0][0].joiningDate).toBe('0001-01-01');
  });

  it('accepts joining date at maximum supported year', async () => {
    const onSubmit = renderCreate();
    fireEvent.change(screen.getByLabelText(/joining date/i), { target: { value: '9999-12-31' } });
    submit();
    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1));
    expect(onSubmit.mock.calls[0][0].joiningDate).toBe('9999-12-31');
  });

  it('sets a strict native date format and supported year limits', () => {
    renderCreate();
    for (const name of [/date of birth/i, /joining date/i]) {
      const input = screen.getByLabelText(name) as HTMLInputElement;
      expect(input.type).toBe('date');
      expect(input).toHaveAttribute('min', '0001-01-01');
      expect(input).toHaveAttribute('pattern', '[0-9]{4}-[0-9]{2}-[0-9]{2}');
    }
    expect(screen.getByLabelText(/joining date/i)).toHaveAttribute('max', '9999-12-31');
  });

  it('sanitizes malformed persisted dates before populating an edit form', () => {
    render(
      <EmployeeForm
        mode="edit"
        employee={sampleEmployee({ dateOfBirth: '275760-01-11', joiningDate: '222222-01-05' })}
        departments={[]}
        onSubmit={vi.fn()}
      />,
    );
    expect((screen.getByLabelText(/date of birth/i) as HTMLInputElement).value).toBe('');
    expect((screen.getByLabelText(/joining date/i) as HTMLInputElement).value).toBe('');
  });
});
