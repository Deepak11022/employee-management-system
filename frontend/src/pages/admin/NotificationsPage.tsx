import { Button, Chip, Paper } from '@mui/material';
import { useState } from 'react';
import { DataTable, Column } from '../../components/tables/DataTable';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { useAsync } from '../../hooks/useAsync';
import { notificationApi } from '../../api/notificationApi';
import { Notification } from '../../types';
import { fmtDateTime, titleCase } from '../../utils/format';

export function NotificationsPage() {
  const [unreadOnly, setUnreadOnly] = useState(false);
  const { data, loading, error, reload } = useAsync(() => notificationApi.list(unreadOnly, 0, 100), [unreadOnly]);
  const columns: Column<Notification>[] = [
    { key: 'title', label: 'Title', render: (n) => <strong>{n.title}</strong> },
    { key: 'message', label: 'Message' },
    { key: 'type', label: 'Type', render: (n) => <Chip size="small" label={titleCase(n.type)} /> },
    { key: 'createdAt', label: 'Received', render: (n) => fmtDateTime(n.createdAt) },
    { key: 'read', label: 'Status', render: (n) => <Chip size="small" label={n.read ? 'Read' : 'Unread'} color={n.read ? 'default' : 'primary'} /> },
    { key: 'actions', label: '', render: (n) => !n.read ? <Button size="small" onClick={async () => { await notificationApi.markRead(n.id); await reload(); }}>Mark read</Button> : null },
  ];
  return (
    <>
      <PageHeader title="Notifications" subtitle="Leave, employee, attendance, department updates" actions={<><Button onClick={async () => { await notificationApi.markAllRead(); await reload(); }}>Mark all read</Button><Button onClick={() => setUnreadOnly(!unreadOnly)}>{unreadOnly ? 'Show all' : 'Unread only'}</Button></>} />
      {error && <ErrorAlert message={error} />}
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}>
        <DataTable columns={columns} rows={data?.content ?? []} loading={loading} keyOf={(n) => n.id} emptyTitle="No notifications" />
      </Paper>
    </>
  );
}
