import type { AuthSession } from '../types';

export const ROUTES = {
  login: '/login',
  productionUploadBom: '/production/upload-bom',
  productionWaitingStore: '/production/waiting-store',
  productionAssembly: '/production/assembly',
  storePending: '/store/pending',
  storeIssued: '/store/issued',
  qualityInspections: '/quality/inspections',
  qualityDelivery: '/quality/delivery',
  qualityReplacements: '/quality/replacements',
  panelStatus: '/panel-status',
  adminUsers: '/admin/users',
  adminStations: '/admin/stations',
  adminAudit: '/admin/audit',
} as const;

export function getDefaultRouteForSession(session: AuthSession | null): string {
  if (!session?.token) return ROUTES.login;
  if (session.role === 'ADMIN') return ROUTES.productionUploadBom;
  if (session.department === 'STORE') return ROUTES.storePending;
  if (session.department === 'QUALITY') return ROUTES.qualityInspections;
  return ROUTES.productionUploadBom;
}
