import {
  AppBar, Badge, Box, Button, Chip, CssBaseline, Divider, Drawer, IconButton, List, ListItemButton, ListItemIcon,
  ListItemText, Toolbar, Typography, Avatar, Menu, MenuItem,
} from '@mui/material';
import MenuIcon from '@mui/icons-material/Menu';
import NotificationsIcon from '@mui/icons-material/Notifications';
import LogoutIcon from '@mui/icons-material/Logout';
import DashboardIcon from '@mui/icons-material/Dashboard';
import PeopleIcon from '@mui/icons-material/People';
import ApartmentIcon from '@mui/icons-material/Apartment';
import EventAvailableIcon from '@mui/icons-material/EventAvailable';
import BeachAccessIcon from '@mui/icons-material/BeachAccess';
import AssessmentIcon from '@mui/icons-material/Assessment';
import SettingsIcon from '@mui/icons-material/Settings';
import SmartToyIcon from '@mui/icons-material/SmartToy';
import PersonIcon from '@mui/icons-material/Person';
import AccessTimeIcon from '@mui/icons-material/AccessTime';
import ChecklistIcon from '@mui/icons-material/Checklist';
import { ReactNode, useEffect, useState } from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { notificationApi } from '../../api/notificationApi';
import { Role } from '../../types';

const DRAWER_WIDTH = 268;

interface NavItem { label: string; to: string; icon: ReactNode; roles: Role[] }

const NAV_ITEMS: NavItem[] = [
  { label: 'Admin Dashboard', to: '/admin/dashboard', icon: <DashboardIcon />, roles: ['ADMIN'] },
  { label: 'Employee Management', to: '/admin/employees', icon: <PeopleIcon />, roles: ['ADMIN'] },
  { label: 'Departments', to: '/admin/departments', icon: <ApartmentIcon />, roles: ['ADMIN'] },
  { label: 'Attendance', to: '/admin/attendance', icon: <EventAvailableIcon />, roles: ['ADMIN'] },
  { label: 'Leave Management', to: '/admin/leave', icon: <BeachAccessIcon />, roles: ['ADMIN'] },
  { label: 'Reports', to: '/admin/reports', icon: <AssessmentIcon />, roles: ['ADMIN'] },
  { label: 'Notifications', to: '/admin/notifications', icon: <NotificationsIcon />, roles: ['ADMIN'] },
  { label: 'Settings', to: '/admin/settings', icon: <SettingsIcon />, roles: ['ADMIN'] },
  { label: 'AI Assistant', to: '/admin/ai', icon: <SmartToyIcon />, roles: ['ADMIN'] },

  { label: 'HR Dashboard', to: '/hr/dashboard', icon: <DashboardIcon />, roles: ['HR'] },
  { label: 'Employee Management', to: '/hr/employees', icon: <PeopleIcon />, roles: ['HR'] },
  { label: 'Departments', to: '/hr/departments', icon: <ApartmentIcon />, roles: ['HR'] },
  { label: 'Attendance', to: '/hr/attendance', icon: <EventAvailableIcon />, roles: ['HR'] },
  { label: 'Leave Approval', to: '/hr/leave', icon: <ChecklistIcon />, roles: ['HR'] },
  { label: 'Reports', to: '/hr/reports', icon: <AssessmentIcon />, roles: ['HR'] },
  { label: 'Notifications', to: '/hr/notifications', icon: <NotificationsIcon />, roles: ['HR'] },
  { label: 'AI Assistant', to: '/hr/ai', icon: <SmartToyIcon />, roles: ['HR'] },

  { label: 'My Dashboard', to: '/employee/dashboard', icon: <DashboardIcon />, roles: ['EMPLOYEE'] },
  { label: 'My Profile', to: '/employee/profile', icon: <PersonIcon />, roles: ['EMPLOYEE'] },
  { label: 'My Attendance', to: '/employee/attendance', icon: <AccessTimeIcon />, roles: ['EMPLOYEE'] },
  { label: 'My Leaves', to: '/employee/leaves', icon: <BeachAccessIcon />, roles: ['EMPLOYEE'] },
  { label: 'Apply Leave', to: '/employee/apply-leave', icon: <ChecklistIcon />, roles: ['EMPLOYEE'] },
  { label: 'Notifications', to: '/employee/notifications', icon: <NotificationsIcon />, roles: ['EMPLOYEE'] },
  { label: 'AI Assistant', to: '/employee/ai', icon: <SmartToyIcon />, roles: ['EMPLOYEE'] },
];

export function AppLayout({ children }: { children: ReactNode }) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [unread, setUnread] = useState(0);
  const [anchorEl, setAnchorEl] = useState<null | HTMLElement>(null);
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    let cancelled = false;
    async function poll() { try { const c = await notificationApi.unreadCount(); if (!cancelled) setUnread(c); } catch { /* ignore */ } }
    poll();
    const id = window.setInterval(poll, 60_000);
    return () => { cancelled = true; window.clearInterval(id); };
  }, []);

  const items = NAV_ITEMS.filter((i) => user && i.roles.includes(user.role));
  const notificationRoute = user?.role === 'ADMIN' ? '/admin/notifications'
    : user?.role === 'HR' ? '/hr/notifications' : '/employee/notifications';

  const drawer = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      <Toolbar sx={{ px: 2 }}>
        <Avatar sx={{ bgcolor: 'primary.main', mr: 1.5, width: 34, height: 34 }}>E</Avatar>
        <Box><Typography fontWeight={700}>EMS</Typography><Typography variant="caption" color="text.secondary">Employee Management</Typography></Box>
      </Toolbar>
      <Divider />
      <List sx={{ flexGrow: 1, px: 1, py: 1 }}>
        {items.map((item) => (
          <ListItemButton key={item.to} component={NavLink} to={item.to}
            onClick={() => setMobileOpen(false)}
            sx={{ borderRadius: 1.5, mb: 0.5, '&.active': { bgcolor: 'primary.main', color: 'white', '& .MuiListItemIcon-root': { color: 'white' } } }}>
            <ListItemIcon sx={{ minWidth: 38, color: 'text.secondary' }}>{item.icon}</ListItemIcon>
            <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: 14 }} />
          </ListItemButton>
        ))}
      </List>
      <Divider />
      <Box sx={{ p: 2 }}>
        <Chip label={user?.role ?? ''} size="small" color="primary" variant="outlined" />
      </Box>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default' }}>
      <CssBaseline />
      <AppBar position="fixed" elevation={0} sx={{ width: { md: `calc(100% - ${DRAWER_WIDTH}px)` }, ml: { md: `${DRAWER_WIDTH}px` }, bgcolor: 'background.paper', color: 'text.primary', borderBottom: '1px solid', borderColor: 'divider' }}>
        <Toolbar>
          <IconButton edge="start" onClick={() => setMobileOpen(true)} sx={{ mr: 2, display: { md: 'none' } }} aria-label="open navigation"><MenuIcon /></IconButton>
          <Typography variant="subtitle1" fontWeight={600} sx={{ flexGrow: 1 }} noWrap>
            {user?.role === 'ADMIN' ? 'Admin Portal' : user?.role === 'HR' ? 'HR Portal' : 'Employee Portal'}
          </Typography>
          <IconButton onClick={() => navigate(notificationRoute)} aria-label={`${unread} unread notifications`}>
            <Badge badgeContent={unread} color="error"><NotificationsIcon /></Badge>
          </IconButton>
          <Button startIcon={<Avatar sx={{ width: 28, height: 28, fontSize: 13 }}>{(user?.firstName?.[0] ?? user?.email[0] ?? 'U').toUpperCase()}</Avatar>}
            onClick={(e) => setAnchorEl(e.currentTarget)} sx={{ ml: 1, textTransform: 'none', color: 'text.primary' }}>
            <Box sx={{ display: { xs: 'none', sm: 'block' }, textAlign: 'left' }}>
              <Typography variant="body2" fontWeight={600}>{user?.firstName ? `${user.firstName} ${user.lastName ?? ''}` : user?.email}</Typography>
              <Typography variant="caption" color="text.secondary">{user?.email}</Typography>
            </Box>
          </Button>
          <Menu anchorEl={anchorEl} open={Boolean(anchorEl)} onClose={() => setAnchorEl(null)}>
            <MenuItem onClick={async () => { setAnchorEl(null); await logout(); navigate('/login'); }}>
              <ListItemIcon><LogoutIcon fontSize="small" /></ListItemIcon>Logout
            </MenuItem>
          </Menu>
        </Toolbar>
      </AppBar>

      <Box component="nav" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
        <Drawer variant="temporary" open={mobileOpen} onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{ display: { xs: 'block', md: 'none' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}>
          {drawer}
        </Drawer>
        <Drawer variant="permanent" sx={{ display: { xs: 'none', md: 'block' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH, boxSizing: 'border-box' } }} open>
          {drawer}
        </Drawer>
      </Box>

      <Box component="main" sx={{ flexGrow: 1, p: { xs: 2, md: 3 }, mt: 8, width: { md: `calc(100% - ${DRAWER_WIDTH}px)` }, maxWidth: '100%' }}>
        {children}
      </Box>
    </Box>
  );
}
