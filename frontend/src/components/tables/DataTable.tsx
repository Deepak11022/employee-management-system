import { Paper, Table, TableBody, TableCell, TableContainer, TableHead, TablePagination, TableRow } from '@mui/material';
import { ReactNode } from 'react';
import { EmptyState } from '../feedback/EmptyState';
import { Loading } from '../feedback/Loading';

export interface Column<T> { key: string; label: string; render?: (row: T) => ReactNode; width?: number }

export function DataTable<T>({
  columns, rows, loading = false, emptyTitle = 'No records', emptyMessage, keyOf,
  total = rows.length, page = 0, pageSize = 20, onPageChange, onPageSizeChange,
}: {
  columns: Column<T>[]; rows: T[]; loading?: boolean; emptyTitle?: string; emptyMessage?: string; keyOf: (row: T) => string | number;
  total?: number; page?: number; pageSize?: number; onPageChange?: (page: number) => void; onPageSizeChange?: (size: number) => void;
}) {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
      <TableContainer sx={{ overflowX: 'auto' }}>
        <Table size="small" stickyHeader aria-label={emptyTitle}>
          <TableHead>
            <TableRow>{columns.map((c) => <TableCell key={c.key} sx={{ fontWeight: 700 }}>{c.label}</TableCell>)}</TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={columns.length}><Loading /></TableCell></TableRow>
            ) : rows.length === 0 ? (
              <TableRow><TableCell colSpan={columns.length}><EmptyState title={emptyTitle} message={emptyMessage} /></TableCell></TableRow>
            ) : rows.map((row) => (
              <TableRow key={keyOf(row)} hover>
                {columns.map((c) => <TableCell key={c.key}>{c.render ? c.render(row) : String((row as never)[c.key] ?? '—')}</TableCell>)}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
      {onPageChange && (
        <TablePagination
          component="div" count={total} page={page} rowsPerPage={pageSize}
          onPageChange={(_, p) => onPageChange(p)}
          onRowsPerPageChange={(e) => onPageSizeChange?.(Number(e.target.value))}
          rowsPerPageOptions={[10, 20, 50, 100]}
        />
      )}
    </Paper>
  );
}
