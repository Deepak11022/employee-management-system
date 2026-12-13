import { BrowserRouter, Route, Routes } from 'react-router-dom';
import type { ReactNode } from 'react';
import { AppLayout } from '../components/layout/AppLayout';
import { RequireAuth, RequireRole, RoleHome } from '../auth/RequireAuth';
import { LoginPage } from '../pages/public/LoginPage';
import { RegisterPage } from '../pages/public/RegisterPage';
import { SignupPage } from '../pages/public/SignupPage';
import { UnauthorizedPage } from '../pages/public/UnauthorizedPage';
import { NotFoundPage } from '../pages/public/NotFoundPage';

import { AdminDashboardPage } from '../pages/admin/AdminDashboardPage';
import { EmployeeManagementPage } from '../pages/admin/EmployeeManagementPage';
import { AddEmployeePage, EditEmployeePage } from '../pages/admin/EmployeeFormPages';
import { EmployeeDetailsPage } from '../pages/admin/EmployeeDetailsPage';
import { DepartmentManagementPage } from '../pages/admin/DepartmentManagementPage';
import { AttendanceManagementPage } from '../pages/admin/AttendanceManagementPage';
import { LeaveManagementPage } from '../pages/admin/LeaveManagementPage';
import { ReportsPage } from '../pages/admin/ReportsPage';
import { NotificationsPage } from '../pages/admin/NotificationsPage';
import { SettingsPage } from '../pages/admin/SettingsPage';
import { AiAssistantPage } from '../pages/admin/AiAssistantPage';

import { HrDashboardPage } from '../pages/hr/HrDashboardPage';

import { EmployeeDashboardPage } from '../pages/employee/EmployeeDashboardPage';
import { MyProfilePage } from '../pages/employee/MyProfilePage';
import { MyAttendancePage } from '../pages/employee/MyAttendancePage';
import { MyLeavesPage } from '../pages/employee/MyLeavesPage';
import { ApplyLeavePage } from '../pages/employee/ApplyLeavePage';

function Shell({ children }: { children: ReactNode }) {
  return <RequireAuth><AppLayout>{children}</AppLayout></RequireAuth>;
}

function AdminRoute({ children }: { children: ReactNode }) {
  return <Shell><RequireRole roles={['ADMIN']}>{children}</RequireRole></Shell>;
}
function HrRoute({ children }: { children: ReactNode }) {
  return <Shell><RequireRole roles={['ADMIN', 'HR']}>{children}</RequireRole></Shell>;
}
// HR-only routes restricted to HR operations; ADMIN retains full access per policy
function HrOnlyRoute({ children }: { children: ReactNode }) {
  return <Shell><RequireRole roles={['ADMIN', 'HR']}>{children}</RequireRole></Shell>;
}
function EmployeeRoute({ children }: { children: ReactNode }) {
  return <Shell><RequireRole roles={['EMPLOYEE']}>{children}</RequireRole></Shell>;
}

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        {/* PUBLIC */}
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route path="/unauthorized" element={<UnauthorizedPage />} />
        <Route path="/" element={<RoleHome />} />

        {/* ADMIN */}
        <Route path="/admin/dashboard" element={<AdminRoute><AdminDashboardPage /></AdminRoute>} />
        <Route path="/admin/employees" element={<AdminRoute><EmployeeManagementPage basePath="/admin" /></AdminRoute>} />
        <Route path="/admin/employees/add" element={<AdminRoute><AddEmployeePage /></AdminRoute>} />
        <Route path="/admin/employees/:id" element={<AdminRoute><EmployeeDetailsPage basePath="/admin" /></AdminRoute>} />
        <Route path="/admin/employees/:id/edit" element={<AdminRoute><EditEmployeePage /></AdminRoute>} />
        <Route path="/admin/departments" element={<AdminRoute><DepartmentManagementPage /></AdminRoute>} />
        <Route path="/admin/attendance" element={<AdminRoute><AttendanceManagementPage /></AdminRoute>} />
        <Route path="/admin/leave" element={<AdminRoute><LeaveManagementPage baseTitle="Leave Management" /></AdminRoute>} />
        <Route path="/admin/reports" element={<AdminRoute><ReportsPage /></AdminRoute>} />
        <Route path="/admin/notifications" element={<AdminRoute><NotificationsPage /></AdminRoute>} />
        <Route path="/admin/settings" element={<AdminRoute><SettingsPage /></AdminRoute>} />
        <Route path="/admin/ai" element={<AdminRoute><AiAssistantPage /></AdminRoute>} />

        {/* HR */}
        <Route path="/hr/dashboard" element={<HrRoute><HrDashboardPage /></HrRoute>} />
        <Route path="/hr/employees" element={<HrRoute><EmployeeManagementPage basePath="/hr" canAdd={false} /></HrRoute>} />
        <Route path="/hr/employees/:id" element={<HrRoute><EmployeeDetailsPage basePath="/hr" /></HrRoute>} />
        <Route path="/hr/employees/:id/edit" element={<HrRoute><EditEmployeePage /></HrRoute>} />
        <Route path="/hr/employees/add" element={<HrRoute><AddEmployeePage /></HrRoute>} />
        <Route path="/hr/departments" element={<HrRoute><DepartmentManagementPage /></HrRoute>} />
        <Route path="/hr/attendance" element={<HrRoute><AttendanceManagementPage /></HrRoute>} />
        <Route path="/hr/leave" element={<HrOnlyRoute><LeaveManagementPage approvalOnly baseTitle="Leave Approval" /></HrOnlyRoute>} />
        <Route path="/hr/reports" element={<HrRoute><ReportsPage /></HrRoute>} />
        <Route path="/hr/notifications" element={<HrRoute><NotificationsPage /></HrRoute>} />
        <Route path="/hr/ai" element={<HrRoute><AiAssistantPage /></HrRoute>} />

        {/* EMPLOYEE */}
        <Route path="/employee/dashboard" element={<EmployeeRoute><EmployeeDashboardPage /></EmployeeRoute>} />
        <Route path="/employee/profile" element={<EmployeeRoute><MyProfilePage /></EmployeeRoute>} />
        <Route path="/employee/attendance" element={<EmployeeRoute><MyAttendancePage /></EmployeeRoute>} />
        <Route path="/employee/leaves" element={<EmployeeRoute><MyLeavesPage /></EmployeeRoute>} />
        <Route path="/employee/apply-leave" element={<EmployeeRoute><ApplyLeavePage /></EmployeeRoute>} />
        <Route path="/employee/notifications" element={<EmployeeRoute><NotificationsPage /></EmployeeRoute>} />
        <Route path="/employee/ai" element={<EmployeeRoute><AiAssistantPage /></EmployeeRoute>} />

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </BrowserRouter>
  );
}

