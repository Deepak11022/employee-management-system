import { isValidStrictDate } from './dateValidation';

export function fmtDate(value: string | null | undefined): string {
  if (!value) return '—';
  if (isValidStrictDate(value)) return value;
  const d = new Date(value);
  return isNaN(d.getTime()) ? value : d.toLocaleDateString();
}
export function fmtDateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const d = new Date(value);
  return isNaN(d.getTime()) ? value : d.toLocaleString();
}
export function fmtTime(value: string | null | undefined): string {
  if (!value) return '—';
  const d = new Date(value);
  return isNaN(d.getTime()) ? value : d.toLocaleTimeString();
}
export function titleCase(value: string): string {
  return value.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase());
}
export function statusColor(status: string): 'success' | 'error' | 'warning' | 'info' | 'default' {
  switch (status) {
    case 'ACTIVE': case 'PRESENT': case 'APPROVED': return 'success';
    case 'ABSENT': case 'TERMINATED': case 'REJECTED': case 'INACTIVE': return 'error';
    case 'PENDING': case 'HALF_DAY': case 'ON_LEAVE': return 'warning';
    case 'LEAVE': return 'info';
    default: return 'default';
  }
}
