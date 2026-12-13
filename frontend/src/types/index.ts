export type Role = 'ADMIN' | 'HR' | 'EMPLOYEE';

export interface UserDto {
  id: number;
  email: string;
  role: Role;
  enabled: boolean;
  employeeId: number | null;
  employeeCode: string | null;
  firstName: string | null;
  lastName: string | null;
  profileImage: string | null;
  createdAt: string | null;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserDto;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
  sort: string;
}

export interface Employee {
  id: number;
  employeeCode: string;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  dateOfBirth: string | null;
  gender: string | null;
  address: string | null;
  joiningDate: string;
  designation: string;
  departmentId: number | null;
  departmentName: string | null;
  employmentType: string;
  employmentStatus: string;
  managerId: number | null;
  managerName: string | null;
  profileImage: string | null;
  userId: number | null;
  createdAt: string;
  updatedAt: string;
}

export type EmploymentType = 'FULL_TIME' | 'PART_TIME' | 'CONTRACT' | 'INTERN' | 'TEMPORARY' | 'CONSULTANT';
export type EmploymentStatus =
  | 'ACTIVE' | 'INACTIVE' | 'ON_LEAVE' | 'PROBATION' | 'NOTICE_PERIOD' | 'TERMINATED' | 'RESIGNED';

export interface Department {
  id: number;
  name: string;
  code: string;
  description: string | null;
  headEmployeeId: number | null;
  headEmployeeName: string | null;
  employeeCount: number;
  activeEmployeeCount: number;
  createdAt: string;
  updatedAt: string;
}

export type AttendanceStatus = 'PRESENT' | 'ABSENT' | 'HALF_DAY' | 'LEAVE';

export interface Attendance {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  departmentId: number | null;
  departmentName: string | null;
  attendanceDate: string;
  checkInAt: string | null;
  checkOutAt: string | null;
  workingHours: number;
  status: AttendanceStatus;
  remarks: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface MonthlyAttendanceSummary {
  employeeId: number; year: number; month: number;
  presentDays: number; absentDays: number; halfDayDays: number; leaveDays: number;
  totalRecords: number; totalWorkingHours: number; checkIns: number; checkOuts: number;
}

export interface LeaveType {
  id: number; name: string; description: string | null;
  annualQuota: number | null; paid: boolean; active: boolean;
  createdAt: string; updatedAt: string;
}

export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface LeaveRequest {
  id: number; employeeId: number; employeeName: string; employeeCode: string; departmentName: string | null;
  leaveTypeId: number; leaveTypeName: string; startDate: string; endDate: string; numberOfDays: number;
  reason: string | null; status: LeaveStatus; approvedBy: number | null; approvalRemarks: string | null;
  approvedAt: string | null; createdAt: string; updatedAt: string;
}

export interface LeaveBalance {
  employeeId: number; leaveTypeId: number; leaveTypeName: string; year: number;
  annualQuota: number | null; usedDays: number; pendingDays: number; availableDays: number | null;
  paid: boolean; unlimited: boolean;
}

export interface Notification {
  id: number; type: string; title: string; message: string; read: boolean;
  entityType: string | null; entityId: number | null; createdAt: string;
}

export interface TodayAttendance {
  totalRecords: number; present: number; absent: number; halfDay: number; leave: number;
  checkedIn: number; checkedOut: number; totalActiveEmployees: number; attendanceRatePercent: number;
}

export interface Activity {
  id: number; actorUserId: number | null; action: string; entityType: string;
  entityId: number | null; details: string | null; timestamp: string;
}

export interface DepartmentStats {
  departmentId: number; departmentName: string; departmentCode: string;
  totalEmployees: number; activeEmployees: number; inactiveEmployees: number;
}

export interface AdminDashboard {
  totalEmployees: number; activeEmployees: number; inactiveEmployees: number; totalDepartments: number;
  todaysAttendance: TodayAttendance; employeesOnLeave: number; departmentWiseEmployeeStats: DepartmentStats[];
  attendanceChart: { date: string; present: number; absent: number; halfDay: number; leave: number; total: number }[];
  recentEmployeeActivities: Activity[];
}

export interface HrDashboard {
  employeeStatistics: {
    totalEmployees: number; activeEmployees: number; inactiveEmployees: number; onLeave: number;
    probation: number; totalDepartments: number;
  };
  pendingLeaveRequests: number; pendingLeave: LeaveRequest[]; attendanceOverview: TodayAttendance;
  departmentStatistics: DepartmentStats[]; recentActivities: Activity[];
}

export interface EmployeeDashboard {
  profile: Employee; todaysAttendance: Attendance | null; checkedIn: boolean; checkedOut: boolean;
  monthlyAttendance: MonthlyAttendanceSummary; leaveBalance: LeaveBalance[];
  leaveRequestStatus: { pending: number; approved: number; rejected: number; cancelled: number; total: number };
  recentNotifications: Notification[];
}

export interface ReportTable { title: string; headers: string[]; rows: string[][]; }
