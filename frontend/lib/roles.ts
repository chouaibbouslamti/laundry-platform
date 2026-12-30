export type RoleCode =
  | 'CUSTOMER'
  | 'PROVIDER'
  | 'ADMIN_SUPER_ADMIN'
  | 'ADMIN_VERIFIER'
  | 'ADMIN_SUPPORT'
  | 'ADMIN_FINANCE';

export type RoleGroup = 'client' | 'provider' | 'admin';

export interface RoleMeta {
  code: RoleCode;
  label: string;
  group: RoleGroup;
  description: string;
  landing: string;
  selfRegister: boolean;
  demoEmail: string;
}

/** All roles supported by the backend (V002 CHECK constraint on identity_user_roles). */
export const ROLES: RoleMeta[] = [
  {
    code: 'CUSTOMER',
    label: 'Client',
    group: 'client',
    description: 'Request pickups, compare quotes and track your laundry orders.',
    landing: '/providers/',
    selfRegister: true,
    demoEmail: 'client@iclean.local',
  },
  {
    code: 'PROVIDER',
    label: 'Provider',
    group: 'provider',
    description: 'Offer laundry services, send quotes and fulfil orders.',
    landing: '/provider/',
    selfRegister: true,
    demoEmail: 'provider@iclean.local',
  },
  {
    code: 'ADMIN_SUPER_ADMIN',
    label: 'Super Admin',
    group: 'admin',
    description: 'Full platform administration and configuration.',
    landing: '/admin/',
    selfRegister: false,
    demoEmail: 'admin@iclean.local',
  },
  {
    code: 'ADMIN_VERIFIER',
    label: 'Admin · Verifier',
    group: 'admin',
    description: 'Review provider verifications and compliance documents.',
    landing: '/admin/',
    selfRegister: false,
    demoEmail: 'verifier@iclean.local',
  },
  {
    code: 'ADMIN_SUPPORT',
    label: 'Admin · Support',
    group: 'admin',
    description: 'Handle disputes, custody revisions and support cases.',
    landing: '/admin/',
    selfRegister: false,
    demoEmail: 'support@iclean.local',
  },
  {
    code: 'ADMIN_FINANCE',
    label: 'Admin · Finance',
    group: 'admin',
    description: 'Oversee payments, commissions and provider payouts.',
    landing: '/admin/',
    selfRegister: false,
    demoEmail: 'finance@iclean.local',
  },
];

/** Password shared by the seeded demo accounts (see DemoAccountSeeder on the backend). */
export const DEMO_PASSWORD = 'Iclean2026!';

const ROLE_BY_CODE = new Map<string, RoleMeta>(ROLES.map((role) => [role.code, role]));

export function roleMeta(code: string): RoleMeta | undefined {
  return ROLE_BY_CODE.get(code);
}

export function roleLabel(code: string): string {
  return roleMeta(code)?.label ?? code;
}

export function isAdminRole(code: string): boolean {
  return code.startsWith('ADMIN_');
}

/** Pick the primary role when an account holds several roles. */
export function primaryRole(roles: string[]): RoleCode {
  const priority: RoleCode[] = [
    'ADMIN_SUPER_ADMIN',
    'ADMIN_VERIFIER',
    'ADMIN_SUPPORT',
    'ADMIN_FINANCE',
    'PROVIDER',
    'CUSTOMER',
  ];
  return priority.find((code) => roles.includes(code)) ?? 'CUSTOMER';
}

/** Where to send a signed-in user based on their roles. */
export function landingForRoles(roles: string[]): string {
  return roleMeta(primaryRole(roles))?.landing ?? '/';
}
