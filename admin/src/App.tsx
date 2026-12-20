import { BrowserRouter, Routes, Route } from "react-router-dom";
import LoginPage from "./pages/LoginPage";
import ForbiddenPage from "./pages/ForbiddenPage";
import ProtectedRoute from "./auth/ProtectedRoute";
import PermissionRoute from "./auth/PermissionRoute";
import AdminLayout from "./components/AdminLayout";
import DashboardPage from "./pages/DashboardPage";
import ContentLibraryPage from "./pages/ContentLibraryPage";
import QuestionEditorPage from "./pages/QuestionEditorPage";
import ReviewQueuePage from "./pages/ReviewQueuePage";
import MediaLibraryPage from "./pages/MediaLibraryPage";
import GenericAdminPage from "./pages/GenericAdminPage";
import CatalogPage from "./pages/CatalogPage";
import ImportsPage from "./pages/ImportsPage";
import CommercePage from "./pages/CommercePage";
import ManualPaymentQueuePage from "./pages/ManualPaymentQueuePage";
import ManualPaymentSettingsPage from "./pages/ManualPaymentSettingsPage";
import DevicesSupportPage from "./pages/DevicesSupportPage";
import DevicePolicyPage from "./pages/DevicePolicyPage";
import AnalyticsPage from "./pages/AnalyticsPage";
import SystemSettingsPage from "./pages/SystemSettingsPage";
import CatalogManagementPage from "./pages/CatalogManagementPage";
import ChapterContentBuilderPage from "./pages/ChapterContentBuilderPage";
import AuditLogPage from "./pages/AuditLogPage";
import UserManagementPage from "./pages/UserManagementPage";
import CatalogDataTransferPage from "./pages/CatalogDataTransferPage";

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forbidden" element={<ForbiddenPage />} />
        <Route element={<ProtectedRoute />}>
          <Route element={<AdminLayout />}>
            <Route path="/" element={<DashboardPage />} />
            <Route element={<PermissionRoute permission="CONTENT_READ" />}>
              <Route path="/content" element={<ContentLibraryPage />} />
              <Route path="/catalog-management" element={<CatalogManagementPage />} />
              <Route path="/chapters/:chapterId/builder" element={<ChapterContentBuilderPage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_READ" />}>
              <Route path="/catalog" element={<CatalogPage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_CREATE" />}>
              <Route path="/questions/new" element={<QuestionEditorPage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_READ" />}>
              <Route path="/questions/:id" element={<QuestionEditorPage />} />
            </Route>
            <Route element={<PermissionRoute permission="MEDIA_MANAGE" />}>
              <Route path="/media" element={<MediaLibraryPage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_REVIEW" />}>
              <Route path="/review" element={<ReviewQueuePage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_CREATE" />}>
              <Route path="/imports" element={<ImportsPage />} />
            </Route>
            <Route element={<PermissionRoute permission="CONTENT_READ" />}>
              <Route path="/data-transfer" element={<CatalogDataTransferPage />} />
            </Route>
            <Route element={<PermissionRoute permission="USER_READ" />}>
              <Route element={<PermissionRoute permission="DEVICE_RESET" />}>
                <Route path="/users" element={<DevicesSupportPage />} />
                <Route path="/users/device-policy" element={<DevicePolicyPage />} />
              </Route>
            </Route>
            <Route
              element={<PermissionRoute permission="ENTITLEMENT_ADJUST" />}
            >
              <Route
                path="/payments"
                element={<CommercePage />}
              />
              <Route
                path="/payments/manual"
                element={<ManualPaymentQueuePage />}
              />
              <Route
                path="/payments/manual-settings"
                element={<ManualPaymentSettingsPage />}
              />
              <Route
                path="/payments-legacy"
                element={
                  <GenericAdminPage
                    title="Payments"
                    eyebrow="COMMERCE"
                    description="Plans, orders, subscriptions and reconciliation."
                    items={[
                      "Plans",
                      "Orders",
                      "Subscriptions",
                      "Reconciliation",
                    ]}
                  />
                }
              />
            </Route>
            <Route element={<PermissionRoute permission="ANALYTICS_READ" />}>
              <Route path="/analytics" element={<AnalyticsPage />} />
            </Route>
            <Route element={<PermissionRoute permission="ROLE_MANAGE" />}><Route path="/settings" element={<SystemSettingsPage />} /></Route>
            <Route element={<PermissionRoute permission="ROLE_MANAGE" />}><Route path="/staff" element={<UserManagementPage />} /></Route>
            <Route element={<PermissionRoute permission="AUDIT_READ" />}><Route path="/audit" element={<AuditLogPage />} /></Route>
          </Route>
        </Route>
      </Routes>
    </BrowserRouter>
  );
}