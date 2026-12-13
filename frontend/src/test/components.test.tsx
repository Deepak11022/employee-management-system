import { render, screen } from '@testing-library/react';
import { StatCard } from '../components/dashboard/StatCard';
import { EmptyState } from '../components/feedback/EmptyState';
import { ConfirmDialog } from '../components/feedback/ConfirmDialog';

describe('reusable components', () => {
  it('renders stat card title + value', () => {
    render(<StatCard title="Total Employees" value={42} />);
    expect(screen.getByText('Total Employees')).toBeInTheDocument();
    expect(screen.getByText('42')).toBeInTheDocument();
  });
  it('renders empty state', () => {
    render(<EmptyState title="No employees" message="Add one" />);
    expect(screen.getByText('No employees')).toBeInTheDocument();
    expect(screen.getByText('Add one')).toBeInTheDocument();
  });
  it('confirm dialog calls handlers', async () => {
    const user = (await import('@testing-library/user-event')).default.setup();
    let confirmed = false; let cancelled = false;
    render(<ConfirmDialog open message="Sure?" onConfirm={() => { confirmed = true; }} onCancel={() => { cancelled = true; }} />);
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    expect(confirmed).toBe(true);
    expect(cancelled).toBe(false);
  });
});
