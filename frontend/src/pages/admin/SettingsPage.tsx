import { Alert, Card, CardContent, Grid, List, ListItem, ListItemText, Paper, Switch, Typography } from '@mui/material';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { useAuth } from '../../auth/AuthContext';

/** Administrative settings. Secrets & environment config are never exposed to the browser. */
export function SettingsPage() {
  const { user } = useAuth();
  return (
    <>
      <PageHeader title="Settings" subtitle="Organization, security, notifications, appearance" />
      <Grid container spacing={2}>
        <Grid item xs={12} md={6}>
          <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}><CardContent>
            <Typography variant="h6" gutterBottom>Account</Typography>
            <List dense>
              <ListItem><ListItemText primary="Signed in as" secondary={user?.email} /></ListItem>
              <ListItem><ListItemText primary="Role" secondary={user?.role} /></ListItem>
              <ListItem><ListItemText primary="Employee Code" secondary={user?.employeeCode ?? '—'} /></ListItem>
            </List>
          </CardContent></Card>
        </Grid>
        <Grid item xs={12} md={6}>
          <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider' }}><CardContent>
            <Typography variant="h6" gutterBottom>Notifications</Typography>
            <List dense>
              <ListItem secondaryAction={<Switch defaultChecked />}><ListItemText primary="In-app notifications" /></ListItem>
              <ListItem secondaryAction={<Switch disabled />}><ListItemText primary="Email notifications" secondary="Extensible - not yet enabled" /></ListItem>
            </List>
          </CardContent></Card>
        </Grid>
        <Grid item xs={12}>
          <Paper elevation={0} sx={{ p: 2, border: '1px solid', borderColor: 'divider' }}>
            <Alert severity="info">
              Server-side secrets (JWT secret, database credentials, AI API keys) are managed through environment
              variables and are never exposed to the frontend. HR permissions are configurable server-side
              (ems.security.hr-permissions). Passwords are BCrypt-hashed; no plaintext is stored.
            </Alert>
          </Paper>
        </Grid>
      </Grid>
    </>
  );
}
