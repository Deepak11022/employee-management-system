import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { LoginPage } from '../pages/public/LoginPage';

vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }));
import { useAuth } from '../auth/AuthContext';

function setup(loginImpl = vi.fn(async () => ({ role: 'ADMIN' }))) {
  vi.mocked(useAuth).mockReturnValue({
    user: null, loading: false, login: loginImpl as never, logout: vi.fn(), refreshUser: vi.fn(), hasRole: vi.fn(),
  });
  render(<MemoryRouter initialEntries={['/login']}><LoginPage /></MemoryRouter>);
  return loginImpl;
}

describe('login form validation', () => {
  it('rejects empty fields', async () => {
    const user = userEvent.setup(); const login = setup();
    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });
  it('rejects invalid email', async () => {
    const user = userEvent.setup(); const login = setup();
    await user.type(screen.getByLabelText(/email/i), 'not-an-email');
    await user.type(screen.getByLabelText(/password/i), 'x');
    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });
  it('submits valid credentials', async () => {
    const user = userEvent.setup(); const login = setup();
    await user.type(screen.getByLabelText(/email/i), 'admin@example.com');
    await user.type(screen.getByLabelText(/password/i), 'password123');
    await user.click(screen.getByRole('button', { name: /sign in/i }));
    await waitFor(() => expect(login).toHaveBeenCalledWith('admin@example.com', 'password123'));
  });
  it('shows server error', async () => {
    const user = userEvent.setup(); const login = setup(vi.fn(async () => { throw new Error('Invalid email or password'); }));
    await user.type(screen.getByLabelText(/email/i), 'admin@example.com');
    await user.type(screen.getByLabelText(/password/i), 'wrong');
    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Invalid email or password')).toBeInTheDocument();
    expect(login).toHaveBeenCalled();
  });
});
