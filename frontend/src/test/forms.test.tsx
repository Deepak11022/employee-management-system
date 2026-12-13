import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { ApplyLeavePage } from '../pages/employee/ApplyLeavePage';

vi.mock('../api/leaveApi', () => ({ leaveApi: { types: vi.fn(async () => []), apply: vi.fn(), my: vi.fn(async () => []) } }));

describe('apply leave form validation', () => {
  it('shows required errors + blocks submit', async () => {
    const user = userEvent.setup();
    render(<MemoryRouter><ApplyLeavePage /></MemoryRouter>);
    await user.click(screen.getByRole('button', { name: /submit request/i }));
    expect(await screen.findByText('Leave type is required')).toBeInTheDocument();
    expect(screen.getByText('Start date is required')).toBeInTheDocument();
    expect(screen.getByText('End date is required')).toBeInTheDocument();
  });
});
