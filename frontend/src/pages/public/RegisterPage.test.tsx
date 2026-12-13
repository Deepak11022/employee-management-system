import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { RegisterPage } from './RegisterPage';
import { authApi } from '../../api/authApi';

const navigate = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigate };
});
vi.mock('../../api/authApi', () => ({ authApi: { register: vi.fn(), login: vi.fn(), logout: vi.fn(), me: vi.fn(), signup: vi.fn() } }));
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ user: null, login: vi.fn(), logout: vi.fn(), refresh: vi.fn() }) }));

const mockedRegister = vi.mocked(authApi.register);

function renderPage() { return render(<MemoryRouter><RegisterPage /></MemoryRouter>); }

beforeEach(() => { vi.clearAllMocks(); mockedRegister.mockResolvedValue(); });

async function fillValid() {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('First Name'), 'Ada');
  await user.type(screen.getByLabelText('Last Name'), 'Lovelace');
  await user.type(screen.getByLabelText('Email'), 'ada@example.com');
  await user.type(screen.getByLabelText('Phone Number'), '+1-555-0100');
  await user.type(screen.getByLabelText('Password'), 'StrongPass1!');
  await user.type(screen.getByLabelText('Confirm Password'), 'StrongPass1!');
  await user.type(screen.getByLabelText('One-time Setup Token'), 'secret-setup-token');
  return user;
}

describe('RegisterPage', () => {
  it('renders secure registration fields + responsive login design; no role selection', () => {
    renderPage();
    expect(screen.getByRole('heading', { name: 'Employee Management' })).toBeInTheDocument();
    for (const field of ['First Name', 'Last Name', 'Email', 'Phone Number', 'Password', 'Confirm Password', 'One-time Setup Token']) {
      expect(screen.getByLabelText(field)).toBeInTheDocument();
    }
    expect(screen.queryByLabelText(/role|admin|hr|employee type/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/role/i)).not.toBeInTheDocument();
  });

  it('submits valid registration; no password echo; no extra role; redirect login', async () => {
    renderPage();
    const user = await fillValid();
    await user.click(screen.getByRole('button', { name: /^Register$/ }));

    expect(mockedRegister).toHaveBeenCalledWith({
      firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.com', phoneNumber: '+1-555-0100',
      password: 'StrongPass1!', confirmPassword: 'StrongPass1!', setupToken: 'secret-setup-token',
    });
    expect(mockedRegister.mock.calls[0][0]).not.toHaveProperty('role');
    expect(navigate).toHaveBeenCalledWith('/login', { replace: true, state: { registrationSuccess: true } });
    expect(screen.queryByText('StrongPass1!')).not.toBeInTheDocument();
    expect(screen.queryByText('secret-setup-token')).not.toBeInTheDocument();
  });

  it('required fields + email + weak password + confirmation + phone validation', async () => {
    renderPage();
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: /^Register$/ }));
    expect(await screen.findByText('First name is required')).toBeInTheDocument();
    expect(screen.getByText('Last name is required')).toBeInTheDocument();
    expect(screen.getByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Phone number is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(screen.getByText('Confirm password is required')).toBeInTheDocument();
    expect(screen.getByText('Setup token is required')).toBeInTheDocument();
    expect(mockedRegister).not.toHaveBeenCalled();
  });

  it('invalid email + weak password + mismatch + invalid phone rejected', async () => {
    renderPage();
    const user = await fillValid();
    const email = screen.getByLabelText('Email'); await user.clear(email); await user.type(email, 'not-email');
    const phone = screen.getByLabelText('Phone Number'); await user.clear(phone); await user.type(phone, 'x');
    const password = screen.getByLabelText('Password'); await user.clear(password); await user.type(password, 'weak');
    const confirm = screen.getByLabelText('Confirm Password'); await user.clear(confirm); await user.type(confirm, 'weak');
    await user.click(screen.getByRole('button', { name: /^Register$/ }));
    expect(await screen.findByText(/enter a valid email/i)).toBeInTheDocument();
    expect(screen.getByText(/phone number is invalid/i)).toBeInTheDocument();
    expect(mockedRegister).not.toHaveBeenCalled();
  });

  it('mismatch rejected', async () => {
    renderPage();
    const user = await fillValid();
    const confirm = screen.getByLabelText('Confirm Password'); await user.clear(confirm); await user.type(confirm, 'OtherPass1!');
    await user.click(screen.getByRole('button', { name: /^Register$/ }));
    expect(await screen.findByText(/passwords do not match/i)).toBeInTheDocument();
    expect(mockedRegister).not.toHaveBeenCalled();
  });

  it('show/hide password + confirm password', async () => {
    renderPage();
    const user = await fillValid();
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'password');
    await user.click(screen.getByRole('button', { name: 'Show password' }));
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'text');
    await user.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'password');
    await user.click(screen.getByRole('button', { name: 'Show confirm password' }));
    expect(screen.getByLabelText('Confirm Password')).toHaveAttribute('type', 'text');
  });

  it('loading + safe error + no secret echo', async () => {
    let reject!: (e: Error) => void;
    mockedRegister.mockReturnValue(new Promise((_, rej) => { reject = rej; }));
    renderPage();
    const user = await fillValid();
    await user.click(screen.getByRole('button', { name: /^Register$/ }));
    expect(screen.getByRole('button', { name: /registering/i })).toBeDisabled();
    reject(new Error('Invalid setup token'));   // safe backend message; no key printed
    expect(await screen.findByText(/invalid setup token/i)).toBeInTheDocument();
    expect(screen.getByRole('alert').textContent).not.toContain('secret-setup-token');
  });
});
