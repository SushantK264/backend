import React, { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Layout } from './components/Layout';
import { getDefaultRouteForSession, ROUTES } from './config/routes';
import type { Department } from './types';

const LoginPage = lazy(() => import('./pages/login/LoginPage').then((m) => ({ default: m.LoginPage })));
const UploadBomPage = lazy(() => import('./pages/production/UploadBomPage').then((m) => ({ default: m.UploadBomPage })));
const WaitingForStorePage = lazy(() =>
  import('./pages/production/WaitingForStorePage').then((m) => ({ default: m.WaitingForStorePage }))
);
const AssemblyPage = lazy(() => import('./pages/production/AssemblyPage').then((m) => ({ default: m.AssemblyPage })));
const PendingRequestsPage = lazy(() =>
  import('./pages/store/PendingRequestsPage').then((m) => ({ default: m.PendingRequestsPage }))
);
const IssuedMaterialsPage = lazy(() =>
  import('./pages/store/IssuedMaterialsPage').then((m) => ({ default: m.IssuedMaterialsPage }))
);
const InspectionsPage = lazy(() =>
  import('./pages/quality/InspectionsPage').then((m) => ({ default: m.InspectionsPage }))
);
const DeliveryPage = lazy(() => import('./pages/quality/DeliveryPage').then((m) => ({ default: m.DeliveryPage })));
const ReplacementsPage = lazy(() =>
  import('./pages/quality/ReplacementsPage').then((m) => ({ default: m.ReplacementsPage }))
);
const PanelStatusPage = lazy(() =>
  import('./pages/panel/PanelStatusPage').then((m) => ({ default: m.PanelStatusPage }))
);
const UsersPage = lazy(() => import('./pages/admin/UsersPage').then((m) => ({ default: m.UsersPage })));
const StationsPage = lazy(() => import('./pages/admin/StationsPage').then((m) => ({ default: m.StationsPage })));
const AuditTrailPage = lazy(() => import('./pages/admin/AuditTrailPage').then((m) => ({ default: m.AuditTrailPage })));

const ProtectedRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { session } = useAuth();
  if (!session?.token) {
    return <Navigate to={ROUTES.login} replace />;
  }
  return <>{children}</>;
};

const DepartmentRoute: React.FC<{ dept: Department[]; children: React.ReactNode }> = ({ dept, children }) => {
  const { session, hasDepartment } = useAuth();
  if (!hasDepartment(...dept)) {
    return <Navigate to={getDefaultRouteForSession(session)} replace />;
  }
  return <>{children}</>;
};

const AdminRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { session, isAdmin } = useAuth();
  if (!isAdmin()) {
    return <Navigate to={getDefaultRouteForSession(session)} replace />;
  }
  return <>{children}</>;
};

const HomeRedirect: React.FC = () => {
  const { session } = useAuth();
  return <Navigate to={getDefaultRouteForSession(session)} replace />;
};

export function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Suspense fallback={null}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/login/login.html" element={<Navigate to={ROUTES.login} replace />} />

            <Route
              path="/"
              element={
                <ProtectedRoute>
                  <Layout />
                </ProtectedRoute>
              }
            >
              <Route index element={<HomeRedirect />} />

              {/* Production */}
              <Route
                path="production/upload-bom"
                element={
                  <DepartmentRoute dept={['PRODUCTION']}>
                    <UploadBomPage />
                  </DepartmentRoute>
                }
              />
              <Route path="production/requests" element={<Navigate to={ROUTES.productionUploadBom} replace />} />
              <Route
                path="production/waiting-store"
                element={
                  <DepartmentRoute dept={['PRODUCTION']}>
                    <WaitingForStorePage />
                  </DepartmentRoute>
                }
              />
              <Route
                path="production/assembly"
                element={
                  <DepartmentRoute dept={['PRODUCTION']}>
                    <AssemblyPage />
                  </DepartmentRoute>
                }
              />
              <Route path="production" element={<Navigate to={ROUTES.productionAssembly} replace />} />

              {/* Store */}
              <Route
                path="store/pending"
                element={
                  <DepartmentRoute dept={['STORE']}>
                    <PendingRequestsPage />
                  </DepartmentRoute>
                }
              />
              <Route
                path="store/issued"
                element={
                  <DepartmentRoute dept={['STORE']}>
                    <IssuedMaterialsPage />
                  </DepartmentRoute>
                }
              />
              <Route path="store" element={<Navigate to={ROUTES.storePending} replace />} />
              <Route path="store/dashboard" element={<Navigate to={ROUTES.storePending} replace />} />

              {/* Quality */}
              <Route
                path="quality/inspections"
                element={
                  <DepartmentRoute dept={['QUALITY']}>
                    <InspectionsPage />
                  </DepartmentRoute>
                }
              />
              <Route
                path="quality/delivery"
                element={
                  <DepartmentRoute dept={['QUALITY', 'PRODUCTION']}>
                    <DeliveryPage />
                  </DepartmentRoute>
                }
              />
              <Route
                path="quality/replacements"
                element={
                  <DepartmentRoute dept={['QUALITY', 'PRODUCTION']}>
                    <ReplacementsPage />
                  </DepartmentRoute>
                }
              />
              <Route
                path="panel-status"
                element={
                  <DepartmentRoute dept={['PRODUCTION', 'QUALITY']}>
                    <PanelStatusPage />
                  </DepartmentRoute>
                }
              />
              <Route path="quality" element={<Navigate to={ROUTES.qualityInspections} replace />} />
              <Route path="quality/dashboard" element={<Navigate to={ROUTES.qualityInspections} replace />} />
              <Route path="delivery" element={<Navigate to={ROUTES.qualityDelivery} replace />} />
              <Route path="replacements" element={<Navigate to={ROUTES.qualityReplacements} replace />} />

              {/* System Admin */}
              <Route
                path="admin/users"
                element={
                  <AdminRoute>
                    <UsersPage />
                  </AdminRoute>
                }
              />
              <Route
                path="admin/stations"
                element={
                  <AdminRoute>
                    <StationsPage />
                  </AdminRoute>
                }
              />
              <Route path="admin/master-data" element={<Navigate to={ROUTES.adminStations} replace />} />
              <Route path="admin/traceability" element={<Navigate to={ROUTES.panelStatus} replace />} />
              <Route
                path="admin/audit"
                element={
                  <AdminRoute>
                    <AuditTrailPage />
                  </AdminRoute>
                }
              />
              <Route path="admin" element={<Navigate to={ROUTES.adminUsers} replace />} />
              <Route path="traceability" element={<Navigate to={ROUTES.panelStatus} replace />} />
              <Route path="audit" element={<Navigate to={ROUTES.adminAudit} replace />} />
            </Route>

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
