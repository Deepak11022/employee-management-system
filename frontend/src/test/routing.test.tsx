import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { vi } from 'vitest';
import { RequireRole } from '../auth/RequireAuth';
import { Role } from '../types';

vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }));
import { useAuth } from '../auth/AuthContext';

function renderGuard(role: Role | null, roles: Role[], initialRoute = '/secret') {
  vi.mocked(useAuth).mockReturnValue({
    user: role ? { id: 1, email: 'u@x.com', role, enabled: true, employeeId: null, employeeCode: null, firstName: null, lastName: null, profileImage: null, createdAt: null } : null,
    loading: false, login: vi.fn(), logout: vi.fn(), refreshUser: vi.fn(), hasRole: vi.fn(),
  });
  render(
    <MemoryRouter initialEntries={[initialRoute]}>
      <Routes>
        <Route path="/login" element={<div>login page</div>} />
        <Route path="/unauthorized" element={<div>unauthorized page</div>} />
        <Route path="/secret" element={<RequireRole roles={roles}><div>secret content</div></RequireRole>} />
      </Routes>
    </MemoryRouter>
  );
}

describe('role-based routing', () => {
  it('redirects unauthenticated users to login', () => { renderGuard(null, ['ADMIN']); expect(screen.getByText('login page')).toBeInTheDocument(); });
  it('blocks authenticated user without role -> unauthorized', () => { renderGuard('EMPLOYEE', ['ADMIN']); expect(screen.getByText('unauthorized page')).toBeInTheDocument(); });
  it('allows matching role', () => { renderGuard('HR', ['ADMIN', 'HR']); expect(screen.getByText('secret content')).toBeInTheDocument(); });
  it('blocks other roles', () => { renderGuard('HR', ['ADMIN']); expect(screen.getByText('unauthorized page')).toBeInTheDocument(); });
});
