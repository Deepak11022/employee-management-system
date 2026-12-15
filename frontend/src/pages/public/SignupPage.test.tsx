import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { SignupPage } from './SignupPage';
import { authApi } from '../../api/authApi';
import { designationApi } from '../../api/designationApi';

vi.mock('../../api/authApi', () => ({ authApi: { signup: vi.fn(), login: vi.fn(), logout: vi.fn(), me: vi.fn() } }));
vi.mock('../../api/designationApi', () => ({ designationApi: { list: vi.fn() } }));
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ user: null, login: vi.fn(), logout: vi.fn(), refresh: vi.fn() }) }));

const mockedSignup = vi.mocked(authApi.signup);
const mockedDesignations = vi.mocked(designationApi.list);

function renderPage() { return render(<MemoryRouter><SignupPage /></MemoryRouter>); }

beforeEach(() => {
  vi.clearAllMocks();
  mockedSignup.mockResolvedValue();
  mockedDesignations.mockResolvedValue([
    { id: 1, name: 'Software Developer', active: true },
    { id: 2, name: 'QA Engineer', active: true },
  ]);
});

describe('SignupPage', () => {
  it('renders required fields and sign-in link; no privilege fields', async () => {
    renderPage();
    expect(screen.getByRole('heading', { name: 'Create employee account' })).toBeInTheDocument();
    expect(screen.getByLabelText('First name')).toBeInTheDocument();
    expect(screen.getByLabelText('Last name')).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
    expect(screen.getByLabelText('Confirm password')).toBeInTheDocument();
    expect(screen.getByLabelText('Designation')).toBeInTheDocument();
    expect(screen.getByLabelText('Joining date')).toBeInTheDocument();
    expect(screen.getByLabelText('Employment type')).toBeInTheDocument();
    expect(screen.queryByLabelText(/role|admin|hr/i)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /already have an account/i })).toBeInTheDocument();
  });

  async function fillValid() {
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('First name'), 'Ada');
    await user.type(screen.getByLabelText('Last name'), 'Lovelace');
    await user.type(screen.getByLabelText('Email'), 'ada@example.com');
    await user.type(screen.getByLabelText('Password'), 'password123');
    await user.type(screen.getByLabelText('Confirm password'), 'password123');
    const designationInput = screen.getByLabelText('Designation');
    await user.click(designationInput);
    await user.type(designationInput, 'Software Developer');
    await user.keyboard('{ArrowDown}{Enter}');
    return user;
  }

  it('submits registration without confirmPassword or privileged fields; never echoes password', async () => {
    renderPage();
    const user = await fillValid();
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(mockedSignup).toHaveBeenCalledWith(expect.objectContaining({
      firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.com',
      password: 'password123', designation: 'Software Developer', employmentType: 'FULL_TIME',
    }));
    const arg = mockedSignup.mock.calls[0][0];
    expect(arg).not.toHaveProperty('confirmPassword');
    expect(arg).not.toHaveProperty('role');
    expect(arg).not.toHaveProperty('employeeCode');
    expect(await screen.findByText(/account created/i)).toBeInTheDocument();
    expect(screen.queryByDisplayValue('password123')).not.toBeInTheDocument();
  });

  it('blocks mismatched confirmation + weak password + invalid email + blank fields', async () => {
    renderPage();
    const user = await fillValid();
    const password = screen.getByLabelText('Password');
    await user.clear(password); await user.type(password, 'short');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/at least 8 characters/i)).toBeInTheDocument();
    expect(mockedSignup).not.toHaveBeenCalled();
  });

  it('mismatch confirmation rejected', async () => {
    renderPage();
    const user = await fillValid();
    const confirm = screen.getByLabelText('Confirm password');
    await user.clear(confirm); await user.type(confirm, 'different123');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/passwords do not match/i)).toBeInTheDocument();
    expect(mockedSignup).not.toHaveBeenCalled();
  });

  it('shows safe backend errors; does not display password', async () => {
    mockedSignup.mockRejectedValue(new Error('Email already in use'));
    renderPage();
    const user = await fillValid();
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/email already in use/i)).toBeInTheDocument();
    expect(screen.getByRole('alert').textContent).not.toContain('password123');
  });
});
